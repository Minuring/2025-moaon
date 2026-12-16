package moaon.backend.article.draft.client;

import java.io.IOException;
import java.net.URL;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public class GitHubWikiContentFinder extends ContentFinder {

    private static final Set<String> GITHUB_HOSTS = Set.of("github.com", "www.github.com");
    private static final Pattern WIKI_PATH = Pattern.compile("^/[^/]+/[^/]+/wiki(/.*)?$");
    private static final String WIKI_BODY = "#wiki-body";
    private static final String WIKI_FOOTER = "#wiki-footer";

    private final long requestTimeoutMillis;

    public GitHubWikiContentFinder(long requestTimeoutMillis) {
        this.requestTimeoutMillis = requestTimeoutMillis;
    }

    @Override
    public FinderCrawlResult crawl(URL url) {
        try {
            WebPage page = WebPage.fetch(url, requestTimeoutMillis);
            if (page.isError()) {
                throw new CustomException(ErrorCode.ARTICLE_NOT_FOUND);
            }
            return new FinderCrawlResult(articleTitle(page.document()), extractContent(page.document()));
        } catch (IOException e) {
            throw new CustomException(ErrorCode.ARTICLE_CRAWL_FAILED, e);
        }
    }

    @Override
    public boolean canHandle(URL url) {
        return GITHUB_HOSTS.contains(url.getHost().toLowerCase(Locale.ROOT)) && WIKI_PATH.matcher(url.getPath()).matches();
    }

    static String extractContent(Document page) {
        Element wikiBody = page.selectFirst(WIKI_BODY);
        if (wikiBody == null) {
            return page.body().text();
        }
        wikiBody.select(WIKI_FOOTER).remove();
        UrlTextLink.removeFrom(wikiBody);
        return wikiBody.text();
    }
}
