package moaon.backend.article.draft.client;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.jsoup.Connection.Response;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public class NaverBlogContentFinder extends ContentFinder {

    private static final List<String> NAVER_BLOG_HOSTS = List.of("blog.naver.com", "m.blog.naver.com");
    private static final String MAIN_FRAME = "iframe#mainFrame";
    private static final String CONTENT_AREA = "div.se-main-container";

    private final long requestTimeoutMillis;

    public NaverBlogContentFinder(long requestTimeoutMillis) {
        this.requestTimeoutMillis = requestTimeoutMillis;
    }

    @Override
    public FinderCrawlResult crawl(URL url) {
        try {
            Document postView = postView(fetch(url), url);
            return new FinderCrawlResult(postView.title(), extractContent(postView));
        } catch (IOException e) {
            throw new CustomException(ErrorCode.ARTICLE_CRAWL_FAILED, e);
        }
    }

    @Override
    public boolean canHandle(URL url) {
        return NAVER_BLOG_HOSTS.contains(url.getHost());
    }

    private Document postView(Document outer, URL pageUrl) throws IOException {
        Element mainFrame = outer.selectFirst(MAIN_FRAME);
        if (mainFrame == null) {
            return outer;
        }
        return fetch(new URL(pageUrl, mainFrame.attr("src")));
    }

    static String extractContent(Document postView) {
        Element contentArea = postView.selectFirst(CONTENT_AREA);
        if (contentArea == null) {
            return postView.body().text();
        }
        return contentArea.text();
    }

    Document fetch(URL url) throws IOException {
        Response response = Jsoup.connect(url.toString())
                .timeout((int) requestTimeoutMillis)
                .ignoreHttpErrors(true)
                .execute();
        if (response.statusCode() >= 400) {
            throw new CustomException(ErrorCode.ARTICLE_NOT_FOUND);
        }
        return response.parse();
    }
}
