package moaon.backend.article.draft.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/*
화면을 JavaScript 로 그리는 사이트가 페이지 안의 JSON 에 HTML 로 넣어 둔 본문.
 */
class EmbeddedBody {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String JSON_SCRIPT = "script[type$=json]";
    private static final Pattern HTML_PARAGRAPH = Pattern.compile("<p[\\s>]");

    private EmbeddedBody() {
    }

    static List<String> findAll(Document page) {
        List<String> htmls = new ArrayList<>();
        for (Element script : page.select(JSON_SCRIPT)) {
            collectHtmls(readJson(script.data()), htmls);
        }
        return htmls.stream()
                .map(PageBody::textOf)
                .filter(text -> !text.isEmpty())
                .toList();
    }

    private static JsonNode readJson(String json) {
        try {
            return OBJECT_MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            return OBJECT_MAPPER.missingNode();
        }
    }

    private static void collectHtmls(JsonNode node, List<String> htmls) {
        if (node.isTextual() && HTML_PARAGRAPH.matcher(node.asText()).find()) {
            htmls.add(node.asText());
        }
        node.forEach(child -> collectHtmls(child, htmls));
    }
}
