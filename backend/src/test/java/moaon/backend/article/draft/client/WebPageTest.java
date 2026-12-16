package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WebPageTest {

    @DisplayName("3MB짜리 페이지(글에 이미지를 글자로 넣은 경우)도 끝에 있는 글(맺음말)까지 받는다.")
    @Test
    void fetch_largePage() throws IOException {
        // given
        String html = "<body><img src='data:image/png;base64," + "A".repeat(3 * 1024 * 1024) + "'><p>맺음말</p></body>";
        HttpServer server = serverResponding(html);

        // when
        WebPage page;
        try {
            page = WebPage.fetch(new URL("http://localhost:" + server.getAddress().getPort() + "/a-1"), 5000);
        } finally {
            server.stop(0);
        }

        // then
        assertThat(page.document().body().text()).isEqualTo("맺음말");
    }

    @DisplayName("호스트가 없는 주소(https:///rss)는 다른 요청 실패와 같이 IOException을 던진다.")
    @Test
    void fetch_urlWithoutHost() throws MalformedURLException {
        // given
        URL url = new URL("https:///rss");

        // when - then
        assertThatThrownBy(() -> WebPage.fetch(url, 5000)).isInstanceOf(IOException.class);
    }

    private HttpServer serverResponding(String html) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = html.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream responseBody = exchange.getResponseBody()) {
                responseBody.write(body);
            }
        });
        server.start();
        return server;
    }
}
