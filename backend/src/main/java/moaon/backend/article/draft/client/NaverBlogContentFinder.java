package moaon.backend.article.draft.client;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public class NaverBlogContentFinder extends ContentFinder {

    private static final List<String> NAVER_BLOG_HOSTS = List.of("blog.naver.com", "m.blog.naver.com");
    private static final String MAIN_FRAME = "iframe#mainFrame";
    /*
    글을 쓴 에디터마다 본문 영역이 다르다: 스마트에디터 ONE, 스마트에디터 3, 스마트에디터 2
     */
    private static final String CONTENT_AREA = "div.se-main-container, .se_component_wrap.sect_dsc, #postViewArea";
    private static final String NOISE = ".se-oglink, .se_og_box, button";

    private final long requestTimeoutMillis;

    public NaverBlogContentFinder(long requestTimeoutMillis) {
        this.requestTimeoutMillis = requestTimeoutMillis;
    }

    @Override
    public FinderCrawlResult crawl(URL url) {
        try {
            Document postView = postView(fetch(url), url);
            return new FinderCrawlResult(articleTitle(postView), extractContent(postView));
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
        contentArea.select(NOISE).remove();
        UrlTextLink.removeFrom(contentArea);
        return contentArea.text();
    }

    Document fetch(URL url) throws IOException {
        WebPage page = WebPage.fetch(url, requestTimeoutMillis);
        if (page.isError()) {
            throw new CustomException(ErrorCode.ARTICLE_NOT_FOUND);
        }
        return page.document();
    }
}
