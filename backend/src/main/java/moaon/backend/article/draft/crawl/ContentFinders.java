package moaon.backend.article.draft.crawl;

import java.net.URL;
import java.util.List;
import moaon.backend.global.util.EnvLoader;
import org.springframework.stereotype.Component;

@Component
public class ContentFinders {

    /*
    등록 글 869편 측정에서 연결(DNS·TCP·TLS)은 최대 0.38초였고, 1초를 넘긴 요청은 모두 연결 뒤 응답을 기다리는 구간이었다.
    그래서 연결은 1초에 포기하고, 요청 전체는 5초까지 기다린다.
    - jsoup: 연결부터 응답을 다 받을 때까지 합친 시간 하나만 받으므로 5초
    - HttpURLConnection(벨로그): TCP 연결 1초, 읽기는 데이터가 끊긴 채 기다리는 시간 4초
    - HttpClient(노션): TCP 연결 1초, 요청 제한은 연결부터 응답 헤더까지라 5초
     */
    private static final long CONNECT_TIMEOUT_MILLIS = 1000L;
    private static final long READ_TIMEOUT_MILLIS = 4000L;
    private static final long CRAWL_TIMEOUT_MILLIS = CONNECT_TIMEOUT_MILLIS + READ_TIMEOUT_MILLIS;

    private static final List<ContentFinder> FINDERS = List.of(
            new TistoryContentFinder(CRAWL_TIMEOUT_MILLIS),
            new NotionContentFinder(
                    CONNECT_TIMEOUT_MILLIS, CRAWL_TIMEOUT_MILLIS,
                    EnvLoader.getEnv("NOTION_USER_ID"),
                    EnvLoader.getEnv("NOTION_TOKEN_V2")
            ),
            new VelogContentFinder(CONNECT_TIMEOUT_MILLIS, READ_TIMEOUT_MILLIS),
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
