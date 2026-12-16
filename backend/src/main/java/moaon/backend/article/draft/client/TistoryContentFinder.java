package moaon.backend.article.draft.client;

import java.io.IOException;
import java.net.URL;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public class TistoryContentFinder extends ContentFinder {

    /*
    티스토리가 사용중인 도메인 주소: tistory.com
    이 외 사용자 지정 도메인 주소는 BodyFinder 가 수행한다.
     */
    public static final String DIV_CONTENT_STYLE = "div.content_style, div.contents_style";

    static final String NOISE = "figure[data-ke-type=opengraph], figure.unsupported, .btn-toggle-moreless";

    private final long requestTimeoutMillis;

    public TistoryContentFinder(long requestTimeoutMillis) {
        this.requestTimeoutMillis = requestTimeoutMillis;
    }

    @Override
    public FinderCrawlResult crawl(URL link) {
        try {
            WebPage page = fetch(link);
            validateLink(page);
            return new FinderCrawlResult(articleTitle(page.document()), extractContent(page.document()));
        } catch (IOException e) {
            throw new CustomException(ErrorCode.ARTICLE_CRAWL_FAILED, e);
        }
    }

    @Override
    public boolean canHandle(URL url) {
        String host = url.getHost();
        return host.endsWith("tistory.com");
    }

    static String extractContent(Document page) {
        Element contentArea = page.selectFirst(DIV_CONTENT_STYLE);
        if (contentArea == null) {
            return new PageBody(page).text();
        }
        contentArea.select(NOISE).remove();
        UrlTextLink.removeFrom(contentArea);
        return contentArea.text();
    }

    WebPage fetch(URL url) throws IOException {
        return WebPage.fetch(url, requestTimeoutMillis);
    }

    private void validateLink(WebPage page) {
        if (page.isForbidden()) {
            throw new CustomException(ErrorCode.ARTICLE_URL_FORBIDDEN);
        }
        if (page.statusCode() == 404) {
            throw new CustomException(ErrorCode.ARTICLE_URL_NOT_FOUND);
        }
        if (page.statusCode() == 410) {
            throw new CustomException(ErrorCode.ARTICLE_URL_GONE);
        }
        if (page.isError()) {
            throw new CustomException(ErrorCode.ARTICLE_NOT_FOUND);
        }
    }
}
