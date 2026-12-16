package moaon.backend.article.draft.crawl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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
            page = WebPage.fetch(new URL("http://localhost:" + server.getAddress().getPort() + "/a-1"), 5000, InetAddress::isLoopbackAddress);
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

    @DisplayName("서버 내부 주소(자기 자신, 사설망, 클라우드 정보 주소, 공유 주소 대역, IPv6 사설망, %2F로 숨긴 내부 주소)는 요청하지 않는다.")
    @ParameterizedTest
    @ValueSource(strings = {
            "http://localhost:8080/actuator", "http://127.0.0.1/a", "http://0.0.0.0/a", "http://10.0.0.5/a",
            "http://172.16.0.1/a", "http://192.168.0.1/a", "http://169.254.169.254/latest/meta-data",
            "http://100.64.0.1/a", "http://[::1]/a", "http://[fd00::1]/a",
            "http://127.0.0.1%2F.evil.test/a"
    })
    void fetch_internalAddress(String url) {
        // when - then
        assertThatThrownBy(() -> WebPage.fetch(new URL(url), 1000))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("허용하지 않는 주소");
    }

    @DisplayName("페이지가 클라우드 정보 주소(169.254.169.254)로 이동시켜도 요청하지 않는다.")
    @Test
    void fetch_redirectToInternalAddress() throws IOException {
        // given
        HttpServer server = serverRedirectingTo("http://169.254.169.254/latest/meta-data");
        URL url = new URL("http://localhost:" + server.getAddress().getPort() + "/a-1");

        // when - then
        try {
            assertThatThrownBy(() -> WebPage.fetch(url, 1000, InetAddress::isLoopbackAddress))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("허용하지 않는 주소");
        } finally {
            server.stop(0);
        }
    }

    @DisplayName("다른 주소(/moved)로 이동시키는 페이지는 이동한 곳의 글(이동한 글)을 받고, 문서의 주소도 이동한 주소가 된다.")
    @Test
    void fetch_redirect() throws IOException {
        // given
        HttpServer server = serverRedirectingTo("/moved");
        String host = "http://localhost:" + server.getAddress().getPort();

        // when
        WebPage page;
        try {
            page = WebPage.fetch(new URL(host + "/a-1"), 5000, InetAddress::isLoopbackAddress);
        } finally {
            server.stop(0);
        }

        // then
        assertAll(
                () -> assertThat(page.document().body().text()).isEqualTo("이동한 글"),
                () -> assertThat(page.document().location()).isEqualTo(host + "/moved")
        );
    }

    @DisplayName("같은 주소로 계속 이동시키는 페이지는 끝없이 요청하지 않고 IOException을 던진다.")
    @Test
    void fetch_endlessRedirect() throws IOException {
        // given
        HttpServer server = serverRedirectingTo("/a-1");
        URL url = new URL("http://localhost:" + server.getAddress().getPort() + "/a-1");

        // when - then
        try {
            assertThatThrownBy(() -> WebPage.fetch(url, 5000, InetAddress::isLoopbackAddress))
                    .isInstanceOf(IOException.class);
        } finally {
            server.stop(0);
        }
    }

    @DisplayName("PDF(application/pdf)는 글로 읽지 않고 IOException을 던진다.")
    @Test
    void fetch_pdf() throws IOException {
        // given
        HttpServer server = serverResponding("%PDF-1.7", "application/pdf");
        URL url = new URL("http://localhost:" + server.getAddress().getPort() + "/a.pdf");

        // when - then
        try {
            assertThatThrownBy(() -> WebPage.fetch(url, 5000, InetAddress::isLoopbackAddress))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("application/pdf");
        } finally {
            server.stop(0);
        }
    }

    @DisplayName("RSS(application/rss+xml)는 XML로 읽어 link 태그 안의 주소(https://a.com/1)를 남긴다.")
    @Test
    void fetch_rss() throws IOException {
        // given
        HttpServer server = serverResponding("<rss><item><link>https://a.com/1</link></item></rss>", "application/rss+xml");
        URL url = new URL("http://localhost:" + server.getAddress().getPort() + "/feed");

        // when
        WebPage page;
        try {
            page = WebPage.fetch(url, 5000, InetAddress::isLoopbackAddress);
        } finally {
            server.stop(0);
        }

        // then
        assertThat(page.document().select("item > link").text()).isEqualTo("https://a.com/1");
    }

    @DisplayName("오류 응답은 상태 코드마다 다른 예외(403: 접근 권한 없음, 404: 없는 주소, 410: 삭제된 페이지, 500: 글을 찾을 수 없음)를 던진다.")
    @ParameterizedTest
    @CsvSource({
            "403, ARTICLE_URL_FORBIDDEN", "404, ARTICLE_URL_NOT_FOUND",
            "410, ARTICLE_URL_GONE", "500, ARTICLE_NOT_FOUND"
    })
    void validateStatus(int statusCode, ErrorCode errorCode) {
        // given
        WebPage page = new WebPage(statusCode, Jsoup.parse("<body>오류 안내</body>"));

        // when - then
        assertThatThrownBy(page::validateStatus)
                .isInstanceOfSatisfying(CustomException.class, e -> assertThat(e.getErrorCode()).isEqualTo(errorCode));
    }

    @DisplayName("한글 도메인(http://한글.localhost)은 실제로 요청하는 이름(xn--bj0bj06e.localhost)으로 바꿔 주소를 확인한다.")
    @Test
    void fetch_koreanDomain() {
        // given
        List<String> checkedHosts = new ArrayList<>();

        // when - then
        assertThatThrownBy(() -> WebPage.fetch(new URL("http://한글.localhost/a"), 1000, address -> {
            checkedHosts.add(address.getHostName());
            return false;
        })).isInstanceOf(IOException.class);
        assertThat(checkedHosts).contains("xn--bj0bj06e.localhost");
    }

    @DisplayName("gzip을 받겠다고 하면 빈 본문을 gzip이라며 이동시키는 서버에서도 이동한 곳의 글(이동한 글)을 받는다.")
    @Test
    void fetch_redirectWithEmptyGzipBody() throws IOException {
        // given
        HttpServer server = serverResponding("<body>이동한 글</body>");
        server.createContext("/a-1", exchange -> {
            String acceptEncoding = exchange.getRequestHeaders().getFirst("Accept-Encoding");
            if (acceptEncoding != null && acceptEncoding.contains("gzip")) {
                exchange.getResponseHeaders().add("Content-Encoding", "gzip");
            }
            exchange.getResponseHeaders().add("Location", "/moved");
            exchange.sendResponseHeaders(302, 0);
            exchange.close();
        });
        URL url = new URL("http://localhost:" + server.getAddress().getPort() + "/a-1");

        // when
        WebPage page;
        try {
            page = WebPage.fetch(url, 5000, InetAddress::isLoopbackAddress);
        } finally {
            server.stop(0);
        }

        // then
        assertThat(page.document().body().text()).isEqualTo("이동한 글");
    }

    private HttpServer serverRedirectingTo(String location) throws IOException {
        HttpServer server = serverResponding("<body>이동한 글</body>");
        server.createContext("/a-1", exchange -> {
            exchange.getResponseHeaders().add("Location", location);
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        return server;
    }

    private HttpServer serverResponding(String html) throws IOException {
        return serverResponding(html, "text/html; charset=utf-8");
    }

    private HttpServer serverResponding(String responseText, String contentType) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = responseText.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", contentType);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream responseBody = exchange.getResponseBody()) {
                responseBody.write(body);
            }
        });
        server.start();
        return server;
    }
}
