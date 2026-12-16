package moaon.backend.article.draft.client;

import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/*
블로그가 새 글을 알리려고 공개하는 RSS·Atom. 보통 최근 글만 들어 있다.
 */
class Feed {

    private static final String MEDIUM_HOST = "medium.com";
    private static final Set<String> BODY_TAGS = Set.of("content:encoded", "content", "description", "summary");
    private static final Pattern TRACKING_PARAMETER = Pattern.compile("(utm_\\w+|source|ref|fbclid|gclid)(=.*)?");

    private final Document document;

    Feed(Document document) {
        this.document = document;
    }

    static URL conventionalUrl(URL articleUrl) throws MalformedURLException {
        if (articleUrl.getHost().equals(MEDIUM_HOST)) {
            String publisher = articleUrl.getPath().replaceFirst("^(/[^/]*).*$", "$1");
            return new URL(articleUrl, publisher.length() > 1 ? "/feed" + publisher : "/feed");
        }
        return new URL(articleUrl, "/feed");
    }

    Optional<FinderCrawlResult> find(URL articleUrl) {
        return document.select("item, entry").stream()
                .filter(entry -> isSameArticle(articleUrl, entry))
                .findFirst()
                .map(entry -> new FinderCrawlResult(entry.select("> title").text(), body(entry)));
    }

    private boolean isSameArticle(URL articleUrl, Element entry) {
        Element link = entry.selectFirst("> link:not([rel]), > link[rel=alternate]");
        if (link == null) {
            return false;
        }
        String entryLink = link.hasAttr("href") ? link.attr("href") : link.text();
        if (entryLink.isBlank()) {
            return false;
        }
        try {
            URL entryUrl = new URL(articleUrl, entryLink);
            return pathAndQuery(articleUrl).equals(pathAndQuery(entryUrl));
        } catch (MalformedURLException e) {
            return false;
        }
    }

    /*
    ?p=10 처럼 쿼리로 글을 구분하는 블로그가 있으므로 추적용 값만 빼고 비교한다.
     */
    private String pathAndQuery(URL url) {
        String path = url.getPath().replaceFirst("/+$", "");
        String query = url.getQuery() == null ? "" : url.getQuery();
        String articleQuery = Arrays.stream(query.split("&"))
                .filter(parameter -> !TRACKING_PARAMETER.matcher(parameter).matches())
                .sorted()
                .collect(Collectors.joining("&"));
        return decode(path + "?" + articleQuery);
    }

    private String decode(String url) {
        try {
            return URLDecoder.decode(url.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return url;
        }
    }

    private String body(Element entry) {
        return entry.children().stream()
                .filter(child -> BODY_TAGS.contains(child.tagName()))
                .map(child -> child.children().isEmpty() ? child.wholeText() : child.html())
                .map(PageBody::textOf)
                .max(Comparator.comparingInt(String::length))
                .orElse("");
    }
}
