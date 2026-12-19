package moaon.backend.article.draft.crawl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;

@Slf4j
public class NotionContentFinder extends ContentFinder {

    private static final String PEEK_PAGE_PARAMETER = "p=";
    private static final Pattern PAGE_ID = Pattern.compile("[0-9a-fA-F]{32}");
    private static final Pattern PAGE_ID_AT_PATH_END = Pattern.compile("([0-9a-fA-F]{32})/?$");
    private static final String SUB_PAGE_TYPE = "page";
    private static final String TABLE_ROW_TYPE = "table_row";
    private static final String TABLE_CELL_DELIMITER = " | ";
    private static final String SYNCED_REFERENCE_TYPE = "transclusion_reference";
    private static final Set<String> NON_BODY_TYPES = Set.of(
            "image", "file", "video", "audio", "pdf", "bookmark", SUB_PAGE_TYPE
    );
    private static final Set<String> MENTION_ANNOTATIONS = Set.of("p", "u");
    private static final String EQUATION_ANNOTATION = "e";
    private static final String DATE_ANNOTATION = "d";
    private static final String LINK_ANNOTATION = "a";
    private static final String CODE_ANNOTATION = "c";
    private static final String PAGE_API_URL = "https://www.notion.so/api/v3/loadPageChunk";
    private static final String BLOCKS_API_URL = "https://www.notion.so/api/v3/syncRecordValuesMain";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /*
    노션이 사용중인 도메인: notion.site, notion.com, notion.so
    이 외 사용자 지정 도메인은 bodyFinder 가 수행한다.
     */
    private static final List<String> NOTION_DOMAIN = List.of(
            "notion.site", "notion.com", "notion.so"
    );

    private final long connectionTimeoutMillis;
    private final long requestTimeoutMillis;
    private final String notionUserId;
    private final String tokenV2;

    public NotionContentFinder(long connectionTimeoutMillis, long requestTimeoutMillis, String notionUserId,
                               String tokenV2) {
        this.connectionTimeoutMillis = connectionTimeoutMillis;
        this.requestTimeoutMillis = requestTimeoutMillis;
        this.notionUserId = notionUserId;
        this.tokenV2 = tokenV2;
    }

    @Override
    public boolean canHandle(URL url) {
        String host = url.getHost();
        return NOTION_DOMAIN.stream().anyMatch(host::endsWith);
    }

    @Override
    public FinderCrawlResult crawl(URL link) {
        String pageId = extractPageId(link);
        ObjectNode blocks = readPageBlocks(requestPage(pageId));
        addMissingBlocks(blocks, pageId, this::requestBlocks, Duration.ofMillis(requestTimeoutMillis));
        return extract(blocks, pageId);
    }

    static FinderCrawlResult extract(String responseBody, String pageId) {
        return extract(readPageBlocks(responseBody), pageId);
    }

    static FinderCrawlResult extract(JsonNode blocks, String pageId) {
        JsonNode page = blockValue(blocks, pageId);
        if (!page.has("type")) {
            throw new CustomException(ErrorCode.ARTICLE_URL_NOT_FOUND);
        }
        List<String> lines = new ArrayList<>();
        appendChildLines(blocks, page, lines, new HashSet<>());
        return new FinderCrawlResult(plainText(page), String.join("\n", lines));
    }

    /*
    페이지 응답에는 긴 글의 뒷부분이나 토글·목록 안의 블록이 빠져 있을 수 있어, 빠진 블록을 따로 요청한다.
     */
    static void addMissingBlocks(
            ObjectNode blocks,
            String pageId,
            Function<List<String>, JsonNode> blockLoader,
            Duration timeLimit
    ) {
        long startedAt = System.nanoTime();
        Set<String> requestedIds = new HashSet<>();
        List<String> missingIds = missingBlockIds(blocks, pageId, requestedIds);
        while (!missingIds.isEmpty()) {
            if (System.nanoTime() - startedAt >= timeLimit.toNanos()) {
                log.warn("노션 본문 일부 누락: 시간 초과, pageId={}, 누락 블록={}", pageId, missingIds.size());
                return;
            }
            try {
                blockLoader.apply(missingIds).fields()
                        .forEachRemaining(block -> blocks.set(block.getKey(), block.getValue()));
            } catch (CustomException e) {
                log.warn("노션 본문 일부 누락: 추가 요청 실패, pageId={}, 누락 블록={}", pageId, missingIds.size(), e);
                return;
            }
            requestedIds.addAll(missingIds);
            missingIds = missingBlockIds(blocks, pageId, requestedIds);
        }
        int inaccessibleCount = missingBlockIds(blocks, pageId, Set.of()).size();
        if (inaccessibleCount > 0) {
            log.warn("노션 본문 일부 누락: 응답에 없는 블록, pageId={}, 누락 블록={}", pageId, inaccessibleCount);
        }
    }

    private static List<String> missingBlockIds(JsonNode blocks, String pageId, Set<String> requestedIds) {
        List<String> missingIds = new ArrayList<>();
        collectMissingBlockIds(blocks, blockValue(blocks, pageId), missingIds, new HashSet<>());
        missingIds.removeAll(requestedIds);
        return missingIds;
    }

    private static void collectMissingBlockIds(
            JsonNode blocks,
            JsonNode parent,
            List<String> missingIds,
            Set<String> visited
    ) {
        for (String childId : childIds(parent)) {
            if (!visited.add(childId)) {
                continue;
            }
            JsonNode child = blockValue(blocks, childId);
            if (!child.has("type")) {
                missingIds.add(childId);
            }
            if (!isSubPage(child)) {
                collectMissingBlockIds(blocks, child, missingIds, visited);
            }
        }
    }

    private static ObjectNode readPageBlocks(String responseBody) {
        if (readBlocks(responseBody) instanceof ObjectNode blocks && !blocks.isEmpty()) {
            return blocks;
        }
        throw new CustomException(ErrorCode.ARTICLE_URL_NOT_FOUND);
    }

    private static JsonNode readBlocks(String responseBody) {
        try {
            return OBJECT_MAPPER.readTree(responseBody).path("recordMap").path("block");
        } catch (JsonProcessingException e) {
            throw new CustomException(ErrorCode.UNKNOWN, e);
        }
    }

    private static void appendChildLines(JsonNode blocks, JsonNode parent, List<String> lines, Set<String> visited) {
        for (String childId : childIds(parent)) {
            if (!visited.add(childId)) {
                continue;
            }
            JsonNode child = blockValue(blocks, childId);
            String text = blockText(child, parent);
            if (!text.isBlank()) {
                lines.add(text);
            }
            if (!isSubPage(child)) {
                appendChildLines(blocks, child, lines, visited);
            }
        }
    }

    private static boolean isSubPage(JsonNode block) {
        return SUB_PAGE_TYPE.equals(block.path("type").asText());
    }

    private static List<String> childIds(JsonNode block) {
        if (SYNCED_REFERENCE_TYPE.equals(block.path("type").asText())) {
            String originalId = block.path("format").path("transclusion_reference_pointer").path("id").asText();
            return originalId.isBlank() ? List.of() : List.of(originalId);
        }
        List<String> childIds = new ArrayList<>();
        block.path("content").forEach(childId -> childIds.add(childId.asText()));
        return childIds;
    }

    private static String blockText(JsonNode block, JsonNode parent) {
        String type = block.path("type").asText();
        if (NON_BODY_TYPES.contains(type)) {
            return "";
        }
        if (TABLE_ROW_TYPE.equals(type)) {
            return tableRowText(block, parent);
        }
        return plainText(block);
    }

    private static String tableRowText(JsonNode row, JsonNode table) {
        JsonNode cells = row.path("properties");
        List<String> columnIds = new ArrayList<>();
        JsonNode columnOrder = table.path("format").path("table_block_column_order");
        if (columnOrder.isArray()) {
            columnOrder.forEach(columnId -> columnIds.add(columnId.asText()));
        } else {
            cells.fieldNames().forEachRemaining(columnIds::add);
        }
        List<String> cellTexts = columnIds.stream().map(columnId -> richText(cells.path(columnId))).toList();
        if (cellTexts.stream().allMatch(String::isBlank)) {
            return "";
        }
        return String.join(TABLE_CELL_DELIMITER, cellTexts);
    }

    private static JsonNode blockValue(JsonNode blocks, String blockId) {
        JsonNode value = blocks.path(blockId).path("value");
        if (value.has("value")) {
            return value.path("value");
        }
        return value;
    }

    private static String plainText(JsonNode block) {
        return richText(block.path("properties").path("title"));
    }

    private static String richText(JsonNode segments) {
        String text = "";
        for (int i = segments.size() - 1; i >= 0; i--) {
            String segmentText = segmentText(segments.get(i));
            if (isLinkOutsideCode(segments.get(i)) && UrlTextLink.isRemovable(segmentText, text)) {
                continue;
            }
            text = segmentText + text;
        }
        return text;
    }

    private static boolean isLinkOutsideCode(JsonNode segment) {
        Set<String> annotationTypes = new HashSet<>();
        segment.path(1).forEach(annotation -> annotationTypes.add(annotation.path(0).asText()));
        return annotationTypes.contains(LINK_ANNOTATION) && !annotationTypes.contains(CODE_ANNOTATION);
    }

    private static String segmentText(JsonNode segment) {
        for (JsonNode annotation : segment.path(1)) {
            String annotationType = annotation.path(0).asText();
            if (EQUATION_ANNOTATION.equals(annotationType)) {
                return annotation.path(1).asText();
            }
            if (DATE_ANNOTATION.equals(annotationType)) {
                return annotation.path(1).path("start_date").asText();
            }
            if (MENTION_ANNOTATIONS.contains(annotationType)) {
                return "";
            }
        }
        return segment.path(0).asText("");
    }

    private String requestPage(String pageId) {
        /*
        verticalColumns 가 페이지 레이아웃 관련 옵션이라는대, 꼭 있어야 api 가 성공하네요..?
        내부 api 라 이유는 잘 모르곘습니다.
         */
        String payload = String.format("""
                {
                  "pageId": "%s",
                  "verticalColumns": true
                }
                """, pageId);

        return post(PAGE_API_URL, payload).body();
    }

    private JsonNode requestBlocks(List<String> blockIds) {
        ObjectNode payload = OBJECT_MAPPER.createObjectNode();
        ArrayNode requests = payload.putArray("requests");
        for (String blockId : blockIds) {
            ObjectNode request = requests.addObject().put("version", -1);
            request.putObject("pointer").put("table", "block").put("id", blockId);
        }
        HttpResponse<String> response = post(BLOCKS_API_URL, payload.toString());
        return readMissingBlocks(response.statusCode(), response.body());
    }

    static JsonNode readMissingBlocks(int statusCode, String responseBody) {
        if (statusCode != HttpURLConnection.HTTP_OK) {
            throw new CustomException(ErrorCode.UNKNOWN);
        }
        return readBlocks(responseBody);
    }

    private HttpResponse<String> post(String apiUrl, String payload) {
        String decodedToken = URLDecoder.decode(tokenV2, StandardCharsets.UTF_8);

        /*
        노션은 token, notionId 만 있다고 해서 정상적인 접근으로 보지 않는다.
        만약 여기서 200 OK 가 나오지 않는다면, 애초에 요청이 잘못 됐다는 뜻이다.
         */
        HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
                .timeout(Duration.ofMillis(requestTimeoutMillis))
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .header("Content-Type", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)")
                .header("cookie", "token_v2=" + decodedToken + "; notion_user_id=" + notionUserId)
                .build();

        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(connectionTimeoutMillis))
                .build()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException | InterruptedException e) {
            throw new CustomException(ErrorCode.UNKNOWN, e);
        }
    }

    static String extractPageId(URL link) {
        String pageId = peekPageId(link).orElseGet(() -> lastPathPageId(link));
        return String.format("%s-%s-%s-%s-%s",
                pageId.substring(0, 8),
                pageId.substring(8, 12),
                pageId.substring(12, 16),
                pageId.substring(16, 20),
                pageId.substring(20)
        );
    }

    private static Optional<String> peekPageId(URL link) {
        if (link.getQuery() == null) {
            return Optional.empty();
        }
        return Arrays.stream(link.getQuery().split("&"))
                .filter(parameter -> parameter.startsWith(PEEK_PAGE_PARAMETER))
                .map(parameter -> parameter.substring(PEEK_PAGE_PARAMETER.length()))
                .filter(value -> PAGE_ID.matcher(value).matches())
                .findFirst();
    }

    private static String lastPathPageId(URL link) {
        Matcher pageId = PAGE_ID_AT_PATH_END.matcher(link.getPath());
        if (!pageId.find()) {
            throw new CustomException(ErrorCode.ARTICLE_URL_NOT_FOUND);
        }
        return pageId.group(1);
    }
}
