package moaon.backend.article.draft.crawl;

import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URL;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.jsoup.Connection;
import org.jsoup.Connection.Response;
import org.jsoup.Jsoup;
import org.jsoup.internal.StringUtil;
import org.jsoup.nodes.Document;

record WebPage(int statusCode, Document document) {

    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 20;
    private static final Pattern TEXT_CONTENT_TYPE = Pattern.compile("(?i)(text/.*|[^;]*[/+]xml.*)?");

    static WebPage fetch(URL url, long timeoutMillis) throws IOException {
        return fetch(url, timeoutMillis, WebPage::isPublic);
    }

    static WebPage fetch(URL url, long timeoutMillis, Predicate<InetAddress> allowedAddress) throws IOException {
        Connection session = Jsoup.newSession()
                .timeout((int) timeoutMillis)
                .maxBodySize(MAX_BYTES)
                .ignoreHttpErrors(true)
                .followRedirects(false)
                .ignoreContentType(true)
                // 이동 응답의 빈 본문을 gzip 이라고 알리는 서버가 있으면 jsoup 이 압축을 풀다 실패한다.
                .header("Accept-Encoding", "identity");
        URL currentUrl = url;
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            Response response = request(session, currentUrl, allowedAddress);
            if (!response.hasHeader("Location")) {
                validateContentType(response);
                return new WebPage(response.statusCode(), response.parse());
            }
            response.bodyStream().close();
            currentUrl = StringUtil.resolve(currentUrl, response.header("Location"));
        }
        throw new IOException("너무 많이 이동하는 주소입니다. url: " + url);
    }

    private static Response request(
            Connection session,
            URL url,
            Predicate<InetAddress> allowedAddress
    ) throws IOException {
        try {
            Connection connection = session.newRequest(url);
            // jsoup 이 주소를 고쳐 쓰므로(%2F 해석, 한글 도메인 변환) 실제로 요청할 주소를 확인한다.
            validateAddress(connection.request().url(), allowedAddress);
            return connection.execute();
        } catch (IllegalArgumentException e) {
            // jsoup 은 https:///rss 처럼 호스트가 없는 주소에 IllegalArgumentException 을 던진다.
            throw new IOException(e);
        }
    }

    private static void validateContentType(Response response) throws IOException {
        String contentType = response.contentType();
        if (contentType != null && !TEXT_CONTENT_TYPE.matcher(contentType).matches()) {
            response.bodyStream().close();
            throw new IOException("글이 아닌 응답입니다. url: %s, contentType: %s".formatted(response.url(), contentType));
        }
    }

    /*
    사용자가 등록한 주소로 서버 안쪽(관리 화면, 클라우드 서버 정보 등)을 요청하지 못하게 한다.
    외부 페이지가 안쪽 주소로 이동시킬 수도 있어 이동할 때마다 확인한다.
     */
    private static void validateAddress(URL url, Predicate<InetAddress> allowedAddress) throws IOException {
        for (InetAddress address : InetAddress.getAllByName(url.getHost())) {
            if (!allowedAddress.test(address)) {
                throw new IOException("허용하지 않는 주소입니다. url: " + url);
            }
        }
    }

    private static boolean isPublic(InetAddress address) {
        return !(address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()
                || isSharedAddress(address) || isUniqueLocalAddress(address));
    }

    // 100.64.0.0/10
    private static boolean isSharedAddress(InetAddress address) {
        byte[] bytes = address.getAddress();
        return bytes.length == 4 && bytes[0] == 100 && (bytes[1] & 0xC0) == 64;
    }

    // fc00::/7
    private static boolean isUniqueLocalAddress(InetAddress address) {
        return address instanceof Inet6Address && (address.getAddress()[0] & 0xFE) == 0xFC;
    }

    boolean isForbidden() {
        return statusCode == 403;
    }

    void validateStatus() {
        if (isForbidden()) {
            throw new CustomException(ErrorCode.ARTICLE_URL_FORBIDDEN);
        }
        if (statusCode == 404) {
            throw new CustomException(ErrorCode.ARTICLE_URL_NOT_FOUND);
        }
        if (statusCode == 410) {
            throw new CustomException(ErrorCode.ARTICLE_URL_GONE);
        }
        if (statusCode >= 400) {
            throw new CustomException(ErrorCode.ARTICLE_NOT_FOUND);
        }
    }
}
