package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class UrlTextLinkTest {

    @DisplayName("주소가 그대로 보이는 링크(https://a.com)는 줄 끝에 있으면 빼고, 같은 줄에 글이 이어지거나 코드이면 남긴다.")
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            <p>출처 <a>https://a.com</a></p>                            | 출처
            <p>문서(<a>https://a.com</a>)</p>                           | 문서()
            <p><a>https://a.com</a><br>다음 줄</p>                      | 다음 줄
            <p><a>https://a.com</a> <a>https://b.com</a></p>            | ''
            <p><b><a>https://a.com</a></b></p><p>다음 문단</p>          | 다음 문단
            <p><a>https://a.com으로</a> 요청한다</p>                    | https://a.com으로 요청한다
            <p><b><a>https://a.com</a></b>로 요청한다</p>               | https://a.com로 요청한다
            <p><a>공식 문서</a></p>                                     | 공식 문서
            <pre><a>https://a.com</a></pre>                             | https://a.com
            <p><a><code>https://a.com</code></a></p>                    | https://a.com
            """)
    void removeFrom(String html, String expected) {
        // given
        Element body = Jsoup.parse(html).body();

        // when
        UrlTextLink.removeFrom(body);

        // then
        assertThat(body.text()).isEqualTo(expected);
    }
}
