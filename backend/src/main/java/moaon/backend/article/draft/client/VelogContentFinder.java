package moaon.backend.article.draft.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.commonmark.Extension;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Tag;

public class VelogContentFinder extends ContentFinder {

    private static final Pattern UNPARSED_BOLD_MARK = Pattern.compile("(?<![/*])(?!(?<=\\s)\\*\\*\\s)\\*\\*(?![/*])");
    private static final Pattern TAG_WITHOUT_ATTRIBUTE_VALUE = Pattern.compile("<([A-Za-z][\\w-]*)([^<>=]*>)");
    private static final List<Extension> MARKDOWN_EXTENSIONS = List.of(
            TablesExtension.create(), StrikethroughExtension.create(), AutolinkExtension.create()
    );
    private static final Parser MARKDOWN_PARSER = Parser.builder().extensions(MARKDOWN_EXTENSIONS).build();
    private static final HtmlRenderer MARKDOWN_RENDERER = HtmlRenderer.builder().extensions(MARKDOWN_EXTENSIONS).build();

    private final long connectionTimeoutMillis;
    private final long readTimeoutMillis;

    public VelogContentFinder(long connectionTimeoutMillis, long readTimeoutMillis) {
        this.connectionTimeoutMillis = connectionTimeoutMillis;
        this.readTimeoutMillis = readTimeoutMillis;
    }

    /*
    벨로그가 사용중인 도메인: velog.io
    이 외 사용자 지정 도메인은 BodyFinder 가 수행한다.
     */
    @Override
    public FinderCrawlResult crawl(URL url) {
        JsonNode post = getPost(url);
        String title = post.path("title").asText();

        return new FinderCrawlResult(title, extractContent(post.path("body").asText()));
    }

    static String extractContent(String markdown) {
        Node document = MARKDOWN_PARSER.parse(markdown);
        document.accept(new GenericTypeEscaper());
        Element body = Jsoup.parseBodyFragment(MARKDOWN_RENDERER.render(document)).body();
        removeUnparsedBoldMarks(body);
        UrlTextLink.removeFrom(body);
        return body.text();
    }

    /*
    CommonMark 는 **"JPA"**는 처럼 문장부호로 끝난 굵게 표시 뒤에 조사가 붙으면 굵게로 읽지 않고 별표를 남긴다.
     */
    private static void removeUnparsedBoldMarks(Element body) {
        body.select("*").stream()
                .filter(element -> element.closest("pre, code") == null)
                .flatMap(element -> element.textNodes().stream())
                .forEach(textNode -> textNode.text(UNPARSED_BOLD_MARK.matcher(textNode.getWholeText()).replaceAll("")));
    }

    private JsonNode getPost(URL url) {
        try {
            String[] parts = url.getPath().split("/");

            if (parts.length < 3) {
                throw new CustomException(ErrorCode.ARTICLE_URL_NOT_FOUND);
            }

            String username = parts[1].replaceFirst("@", "");
            String urlSlug = URLDecoder.decode(parts[2], StandardCharsets.UTF_8);

            String graphqlQuery = """
                    {
                      "query":"query ReadPost($username: String, $url_slug: String) { post(username: $username, url_slug: $url_slug) { title body } }",
                      "operationName":"ReadPost",
                      "variables": {
                        "username": "%s",
                        "url_slug": "%s"
                      }
                    }
                    """.formatted(username, urlSlug);

            HttpURLConnection connection = (HttpURLConnection) URI.create("https://v2.velog.io/graphql").toURL()
                    .openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            connection.setConnectTimeout((int) connectionTimeoutMillis);
            connection.setReadTimeout((int) readTimeoutMillis);
            connection.setDoOutput(true);

            try (OutputStream os = connection.getOutputStream()) {
                os.write(graphqlQuery.getBytes(StandardCharsets.UTF_8));
            }

            try (InputStream inputStream = connection.getInputStream()) {
                String responseJson = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
                ObjectMapper mapper = new ObjectMapper();
                JsonNode root = mapper.readTree(responseJson);

                JsonNode postNode = root.path("data").path("post");
                if (postNode.isNull() || postNode.isMissingNode()) {
                    throw new CustomException(ErrorCode.ARTICLE_URL_NOT_FOUND);
                }
                return postNode;
            } finally {
                connection.disconnect();
            }
        } catch (IOException e) {
            throw new CustomException(ErrorCode.ARTICLE_CRAWL_FAILED);
        }
    }

    @Override
    public boolean canHandle(URL url) {
        String host = url.getHost();
        return host.endsWith("velog.io");
    }

    /*
    Markdown 은 List<String> 의 <String> 을 HTML 태그로 읽으므로, HTML 에 없는 태그는 글자로 되돌린다.
     */
    private static class GenericTypeEscaper extends AbstractVisitor {

        @Override
        public void visit(HtmlInline htmlInline) {
            htmlInline.setLiteral(escapeGenericTypes(htmlInline.getLiteral()));
        }

        @Override
        public void visit(HtmlBlock htmlBlock) {
            htmlBlock.setLiteral(escapeGenericTypes(htmlBlock.getLiteral()));
        }

        private String escapeGenericTypes(String html) {
            return TAG_WITHOUT_ATTRIBUTE_VALUE.matcher(html).replaceAll(tag ->
                    Matcher.quoteReplacement(Tag.isKnownTag(tag.group(1)) ? tag.group() : "&lt;" + tag.group(1) + tag.group(2)));
        }
    }
}
