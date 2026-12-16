package moaon.backend.article.draft.client;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import net.dankito.readability4j.Readability4J;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/*
처음 보는 블로그 페이지에서 글쓴이가 쓴 본문만 가려낸다.
이름 규칙은 무작위 개발 블로그의 RSS 전문과 비교해, 본문에는 거의 쓰이지 않는 이름만 잡음으로 정했다.
 */
@Slf4j
class PageBody {

    private static final String NON_TEXT = "script, style, noscript";
    private static final String COMMON_NOISE = NON_TEXT + ", nav, button, select,"
            + " header:not(section header), footer:not(section footer)";
    private static final String LINE_NUMBER = ":is(.gutter, .lineno, .linenos, .number-line):matches(^[\\d\\s]*$)";
    private static final String THEME_NOISE = ".sidebar__right, [class^=Footer__], [class^=Bio__],"
            + " div:has(> span:matchesOwn(^Share:$))";
    private static final String NOISE = String.join(", ", COMMON_NOISE, LINE_NUMBER, THEME_NOISE,
            TistoryContentFinder.NOISE);
    private static final Pattern NOISE_NAME = Pattern.compile("(?i)((site|post|entry|article|blog|page|jp)[-_]?)?("
            + "comments?([-_]?(list|area|section|wrapper|container|thread|form|respond))?|respond"
            + "|disqus(_thread)?|dsq-brlink|utterances|giscus"
            + "|related([-_]?(posts?|articles?|content))?|(popular|recent|latest|more)[-_]?posts?\\d*|another_category"
            + "|shar(e|ing)([-_]?(buttons?|links?|icons?|bar|this))?|sharedaddy|post-flair"
            + "|social([-_]?(share|links?|icons?|buttons?))?|container_postbtn"
            + "|author([-_]?(box|bio|info|card))?|about[-_]?author|profile|h-card|copyright"
            + "|meta|date|tags?([-_]?list)?|header|footer"
            + "|nav(bar|igation)?|menu|breadcrumbs?|pagination|pager|toc|table-of-contents"
            + "|newsletter|subscribe|subscription|sr-only|screen-reader-text)"
            + "|(post|entry|article)[-_]?info");
    private static final Pattern BODY_NAME = Pattern.compile("(?i)(e|entry|post|article|blog|blog-?post|story|single|gh)"
            + "[-_]{0,2}(content|contents|body|text)");
    private static final List<Predicate<Element>> BODY_MARKS_BY_PRIORITY = List.of(
            element -> element.is("[itemprop~=\\barticleBody\\b], [itemprop=text], .contents_style, .markdown-body"),
            element -> hasName(element, BODY_NAME) || element.is(".markdown, .prose, .post-container, .wrap-content"),
            element -> element.is("article")
    );
    private static final double MAX_NOISE_SHARE_OF_PAGE = 0.5;
    private static final double MIN_BODY_SHARE = 0.5;
    private static final double MIN_MARKED_SHARE_OF_ESTIMATED = 0.3;
    private static final double MIN_INNER_BODY_SHARE = 0.5;
    private static final double MIN_SHARE_AMONG_MARKED_AREAS = 0.8;
    private static final int MAX_CODE_LABEL_LENGTH = 100;
    private static final String CODE_INDEX = "data-code-index";

    private final Document page;

    PageBody(Document page) {
        this.page = page.clone();
    }

    static String textOf(String bodyHtml) {
        Element body = Jsoup.parse(bodyHtml).body();
        body.select(NON_TEXT).remove();
        UrlTextLink.removeFrom(body);
        return body.text();
    }

    String text() {
        String wholeText = page.body().text();
        removeNoise();
        if (!page.body().hasText()) {
            return wholeText;
        }
        Element body = findBody();
        UrlTextLink.removeFrom(body);
        return body.text();
    }

    private void removeNoise() {
        double maxLength = length(page.body()) * MAX_NOISE_SHARE_OF_PAGE;
        page.body().select("*").stream()
                .filter(element -> element != page.body())
                .filter(element -> element.is(NOISE) || isNamedNoise(element))
                .filter(element -> length(element) <= maxLength)
                .forEach(Element::remove);
    }

    /*
    소제목의 id 는 블로그 도구가 제목 글자로 만들어 menu, tags 처럼 잡음 이름과 겹칠 수 있다.
     */
    private static boolean isNamedNoise(Element element) {
        return !element.is("h1, h2, h3, h4, h5, h6") && element.closest("pre") == null && hasName(element, NOISE_NAME);
    }

    private static boolean hasName(Element element, Pattern name) {
        return name.matcher(element.id()).matches()
                || element.classNames().stream().anyMatch(className -> name.matcher(className).matches());
    }

    /*
    본문 표시가 있어도 추정한 본문보다 훨씬 짧으면 관련 글 카드나 본문의 일부이므로 쓰지 않는다.
     */
    private Element findBody() {
        double minLength = length(page.body()) * MIN_BODY_SHARE;
        Optional<Element> estimatedArea = estimatedArea();
        double minMarkedLength = estimatedArea.map(area -> length(area) * MIN_MARKED_SHARE_OF_ESTIMATED).orElse(minLength);
        return BODY_MARKS_BY_PRIORITY.stream()
                .flatMap(mark -> markedArea(mark).stream())
                .filter(area -> length(area) >= Math.min(minLength, minMarkedLength))
                .findFirst()
                .or(() -> estimatedArea.filter(area -> length(area) >= minLength))
                .orElse(page.body());
    }

    private Optional<Element> markedArea(Predicate<Element> mark) {
        List<Element> areas = withoutNesting(page.body().select("*").stream()
                .filter(element -> element != page.body() && element.hasText())
                .filter(mark)
                .toList());
        int totalLength = areas.stream().mapToInt(PageBody::length).sum();
        return areas.stream()
                .max(Comparator.comparingInt(PageBody::length))
                .filter(area -> length(area) >= totalLength * MIN_SHARE_AMONG_MARKED_AREAS);
    }

    /*
    겹친 영역 중 안쪽이 글의 대부분을 담고 있으면 바깥은 감싸는 틀로 보고, 아니면 안쪽을 본문의 일부로 본다.
     */
    private static List<Element> withoutNesting(List<Element> areas) {
        List<Element> withoutWrappers = areas.stream()
                .filter(area -> areas.stream().noneMatch(inner -> inner != area && inner.parents().contains(area)
                        && length(inner) >= length(area) * MIN_INNER_BODY_SHARE))
                .toList();
        return withoutWrappers.stream()
                .filter(area -> area.parents().stream().noneMatch(withoutWrappers::contains))
                .toList();
    }

    private Optional<Element> estimatedArea() {
        Document copy = page.clone();
        List<Element> codes = replaceCodesWithParagraphs(copy);
        try {
            Optional<Element> area = Optional.ofNullable(
                    new Readability4J(copy.location(), copy).parse().getArticleContent());
            area.ifPresent(element -> restoreCodes(element, codes));
            return area;
        } catch (RuntimeException e) {
            // Readability4J 가 드물게 본문 후보를 고르지 못하고 IllegalStateException 을 던진다.
            log.warn("본문 영역을 추정하지 못했습니다. url: {}", page.location(), e);
            return Optional.empty();
        }
    }

    /*
    추정기는 문장이 없는 코드와 코드를 감싼 상자를 본문이 아니라고 보고 지우므로, 추정하는 동안 문단으로 바꿔 둔다.
     */
    private static List<Element> replaceCodesWithParagraphs(Document page) {
        List<Element> codes = List.copyOf(page.select("pre:not(pre pre)"));
        for (int i = 0; i < codes.size(); i++) {
            Element code = codes.get(i);
            unwrapCodeBox(code);
            code.replaceWith(new Element("p").attr(CODE_INDEX, String.valueOf(i)).text(code.text()));
        }
        return codes;
    }

    private static void unwrapCodeBox(Element code) {
        int maxLength = length(code) + MAX_CODE_LABEL_LENGTH;
        while (code.parent() != null && code.parent().is("div, figure") && length(code.parent()) <= maxLength) {
            code.parent().unwrap();
        }
    }

    private static void restoreCodes(Element area, List<Element> codes) {
        area.select("[" + CODE_INDEX + "]")
                .forEach(paragraph -> paragraph.replaceWith(codes.get(Integer.parseInt(paragraph.attr(CODE_INDEX)))));
    }

    private static int length(Element element) {
        return element.text().length();
    }
}
