package moaon.backend.article.draft.client;

import java.util.regex.Pattern;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

/*
출처 https://docs.spring.io 처럼 글 대신 주소를 그대로 보여 주는 링크.
https://a.com 으로 요청한다 처럼 같은 줄에 글이 이어지면 문장의 일부이므로 본문으로 본다.
 */
class UrlTextLink {

    private static final Pattern URL = Pattern.compile("https?://\\S+");
    private static final Pattern TEXT_ON_FIRST_LINE = Pattern.compile("^.*[\\p{L}\\p{N}]");
    private static final String LINK_OUTSIDE_CODE = "a:not(pre a, code a, :has(code))";

    private UrlTextLink() {
    }

    static void removeFrom(Element contentArea) {
        // 주소가 나란히 있으면 뒤의 주소를 먼저 지워야 앞의 주소 뒤에 글이 없음을 알 수 있다.
        for (Element link : contentArea.select(LINK_OUTSIDE_CODE).reversed()) {
            if (isRemovable(link.text(), textAfter(link))) {
                link.remove();
            }
        }
    }

    static boolean isRemovable(String linkText, String textAfter) {
        return URL.matcher(linkText.strip()).matches() && !TEXT_ON_FIRST_LINE.matcher(textAfter).find();
    }

    private static String textAfter(Element link) {
        StringBuilder text = new StringBuilder();
        for (Element inline = link; inline != null && !inline.isBlock(); inline = inline.parent()) {
            for (Node next = inline.nextSibling(); next != null; next = next.nextSibling()) {
                if (next instanceof Element element && (element.isBlock() || element.nameIs("br"))) {
                    return text.toString();
                }
                if (next instanceof TextNode textNode) {
                    text.append(textNode.getWholeText());
                }
                if (next instanceof Element element) {
                    text.append(element.wholeText());
                }
            }
        }
        return text.toString();
    }
}
