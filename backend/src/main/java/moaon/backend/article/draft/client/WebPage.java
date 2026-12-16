package moaon.backend.article.draft.client;

import java.io.IOException;
import java.net.URL;
import org.jsoup.Connection.Response;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

record WebPage(int statusCode, Document document) {

    private static final int MAX_BYTES = 10 * 1024 * 1024;

    static WebPage fetch(URL url, long timeoutMillis) throws IOException {
        try {
            Response response = Jsoup.connect(url.toString())
                    .timeout((int) timeoutMillis)
                    .maxBodySize(MAX_BYTES)
                    .ignoreHttpErrors(true)
                    .execute();
            return new WebPage(response.statusCode(), response.parse());
        } catch (IllegalArgumentException e) {
            // jsoup 은 https:///rss 처럼 호스트가 없는 주소에 IllegalArgumentException 을 던진다.
            throw new IOException(e);
        }
    }

    boolean isForbidden() {
        return statusCode == 403;
    }

    boolean isError() {
        return statusCode >= 400;
    }
}
