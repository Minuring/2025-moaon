package moaon.backend.article.draft.client;

import java.net.URL;
import java.util.List;
import moaon.backend.global.util.EnvLoader;
import org.springframework.stereotype.Component;

@Component
public class ContentFinders {

    private static final long CRAWL_TIMEOUT_MILLIS = 5000L;

    private static final List<ContentFinder> FINDERS = List.of(
            new TistoryContentFinder(CRAWL_TIMEOUT_MILLIS),
            new NotionContentFinder(
                    CRAWL_TIMEOUT_MILLIS, CRAWL_TIMEOUT_MILLIS,
                    EnvLoader.getEnv("NOTION_USER_ID"),
                    EnvLoader.getEnv("NOTION_TOKEN_V2")
            ),
            new VelogContentFinder(CRAWL_TIMEOUT_MILLIS, CRAWL_TIMEOUT_MILLIS),
            new NaverBlogContentFinder(CRAWL_TIMEOUT_MILLIS),
            new GitHubWikiContentFinder(CRAWL_TIMEOUT_MILLIS),
            new BodyFinder(CRAWL_TIMEOUT_MILLIS)
    );

    public ContentFinder getFinder(URL url) {
        return FINDERS.stream()
                .filter(contentFinder -> contentFinder.canHandle(url))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("[ERROR] 지원하지 않는 URL 입니다."));
    }
}
