package moaon.backend.article.draft.client;

import java.io.IOException;
import java.net.URL;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.jsoup.nodes.Document;

@Slf4j
public class BodyFinder extends ContentFinder {

    private static final String FEED_LINK = "link[rel=alternate][type=application/rss+xml], link[rel=alternate][type=application/atom+xml]";
    private static final String MOVED_NOTICE = "head > meta[http-equiv=refresh]";
    private static final Pattern MOVED_URL = Pattern.compile("(?i)^\\s*0\\s*;\\s*url\\s*=\\s*['\"]?([^'\"]+)");
    /*
    본문을 못 찾은 페이지에는 메뉴나 안내 문구만 남는다. 짧은 글과 구분하려고 다른 곳의 본문이 훨씬 길 때만 바꾼다.
     */
    private static final int SUSPICIOUS_LENGTH = 1000;
    private static final int MIN_LENGTH_RATIO_OF_FOUND_BODY = 3;
    /*
    전문 없이 Continue reading 같은 안내나 요약만 싣는 RSS 가 있다.
     */
    private static final int MIN_FEED_BODY_LENGTH = 300;

    private final long requestTimeoutMillis;

    public BodyFinder(long requestTimeoutMillis) {
        this.requestTimeoutMillis = requestTimeoutMillis;
    }

    @Override
    public FinderCrawlResult crawl(URL url) {
        try {
            WebPage page = fetchFollowingMovedNotice(url);
            if (page.isForbidden()) {
                return findInFeed(Feed.conventionalUrl(url).toString(), url)
                        .filter(article -> article.content().length() >= MIN_FEED_BODY_LENGTH)
                        .orElseThrow(() -> new CustomException(ErrorCode.ARTICLE_NOT_FOUND));
            }
            if (page.isError()) {
                throw new CustomException(ErrorCode.ARTICLE_NOT_FOUND);
            }
            return extract(page.document(), new URL(page.document().location()));
        } catch (IOException e) {
            throw new CustomException(ErrorCode.ARTICLE_CRAWL_FAILED, e);
        }
    }

    @Override
    public boolean canHandle(URL url) {
        return true;
    }

    private WebPage fetchFollowingMovedNotice(URL url) throws IOException {
        WebPage page = fetch(url);
        Matcher movedUrl = MOVED_URL.matcher(page.document().select(MOVED_NOTICE).attr("content"));
        if (movedUrl.find()) {
            return fetch(new URL(new URL(page.document().location()), movedUrl.group(1).strip()));
        }
        return page;
    }

    private FinderCrawlResult extract(Document page, URL url) {
        String body = new PageBody(page).text();
        if (body.length() < SUSPICIOUS_LENGTH) {
            body = findFarLongerBodyElsewhere(page, url, body);
        }
        return new FinderCrawlResult(articleTitle(page), body);
    }

    private String findFarLongerBodyElsewhere(Document page, URL url, String pageBody) {
        List<String> embeddedBodies = EmbeddedBody.findAll(page);
        if (isShownOnPage(embeddedBodies, pageBody)) {
            return pageBody;
        }
        return embeddedBodies.stream()
                .max(Comparator.comparingInt(String::length))
                .filter(embeddedBody -> isFarLonger(embeddedBody, pageBody))
                .or(() -> findInFeed(page.select(FEED_LINK).attr("abs:href"), url)
                        .map(FinderCrawlResult::content)
                        .filter(feedBody -> isFarLonger(feedBody, pageBody)))
                .orElse(pageBody);
    }

    /*
    화면의 글이 JSON 에도 있으면 본문을 제대로 찾은 것이고, JSON 의 더 긴 글은 관련 글이다.
     */
    private boolean isShownOnPage(List<String> embeddedBodies, String body) {
        return embeddedBodies.stream()
                .anyMatch(embeddedBody -> body.contains(embeddedBody) && embeddedBody.length() * 2 >= body.length());
    }

    private boolean isFarLonger(String found, String body) {
        return found.length() >= body.length() * MIN_LENGTH_RATIO_OF_FOUND_BODY;
    }

    private Optional<FinderCrawlResult> findInFeed(String feedUrl, URL articleUrl) {
        if (feedUrl.isEmpty()) {
            return Optional.empty();
        }
        try {
            return new Feed(fetch(new URL(feedUrl)).document()).find(articleUrl);
        } catch (IOException e) {
            log.info("RSS 를 받지 못했습니다. url: {}", feedUrl, e);
            return Optional.empty();
        }
    }

    WebPage fetch(URL url) throws IOException {
        return WebPage.fetch(url, requestTimeoutMillis);
    }
}
