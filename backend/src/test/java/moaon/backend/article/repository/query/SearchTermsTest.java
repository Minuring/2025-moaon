package moaon.backend.article.repository.query;

import moaon.backend.global.sql.SqlBuilder;
import moaon.backend.article.repository.query.ArticleTextSearchQuery.SearchTerms;
import moaon.backend.global.domain.SearchKeyword;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

class SearchTermsTest {

    @DisplayName("전문검색어는 두 글자 단어를 '+단어*', 세 글자 이상 단어를 '+앞 두 글자', 한 글자 단어를 '단어*'로 만든다.")
    @Test
    void fullTextQuery() {
        // when
        SearchTerms terms = SearchTerms.of(new SearchKeyword("성능 리팩터링 a"));

        // then
        assertThat(terms.fullTextQuery()).isEqualTo("+성능* +리팩 a*");
    }

    @DisplayName("대문자는 소문자로 바꾸고, 특수문자를 경계로 단어를 나눈다.")
    @Test
    void normalizeWords() {
        // when
        SearchTerms terms = SearchTerms.of(new SearchKeyword("Spring/JPA"));

        // then
        assertThat(terms.twoOrMoreCharWords()).containsExactly("spring", "jpa");
    }

    @DisplayName("세 글자 이상 단어(리팩터링)만 단어 전체 LIKE 조건을 만들고, 두 글자 단어(성능)는 만들지 않는다.")
    @Test
    void wholeWordLikeConditions() {
        // given
        SqlBuilder sql = new SqlBuilder();
        SearchTerms terms = SearchTerms.of(new SearchKeyword("성능 리팩터링"));

        // when
        List<String> conditions = terms.wholeWordLikeConditions(sql);

        // then
        assertThat(conditions).extracting(condition -> sql.query(condition).toString())
                .containsExactly("(a.title LIKE '%리팩터링%' OR a.summary LIKE '%리팩터링%')");
    }

    @DisplayName("두 글자 이상 단어가 있으면 한 글자 단어는 빼고, 두 글자 이상 단어를 모두 포함(AND)하는 LIKE 조건을 만든다.")
    @Test
    void likeConditionWithTwoOrMoreCharWords() {
        // given
        SearchTerms terms = SearchTerms.of(new SearchKeyword("성능 a 개선"));
        SqlBuilder sql = new SqlBuilder();

        // when
        String condition = terms.likeCondition(sql);

        // then
        assertThat(sql.query(condition)).hasToString(
                "((a.title LIKE '%성능%' OR a.summary LIKE '%성능%') AND (a.title LIKE '%개선%' OR a.summary LIKE '%개선%'))");
    }

    @DisplayName("한 글자 단어만 있으면 그중 하나라도 포함(OR)하는 LIKE 조건을 만든다.")
    @Test
    void likeConditionWithOnlyOneCharWords() {
        // given
        SearchTerms terms = SearchTerms.of(new SearchKeyword("a b"));
        SqlBuilder sql = new SqlBuilder();

        // when
        String condition = terms.likeCondition(sql);

        // then
        assertThat(sql.query(condition)).hasToString(
                "((a.title LIKE '%a%' OR a.summary LIKE '%a%') OR (a.title LIKE '%b%' OR a.summary LIKE '%b%'))");
    }

    @DisplayName("특수문자뿐이면 검색할 단어가 없고, 한 글자 단어라도 있으면 검색할 단어가 있다.")
    @Test
    void hasNoSearchableWord() {
        // when - then
        assertAll(
                () -> assertThat(SearchTerms.of(new SearchKeyword("!@#")).hasNoSearchableWord()).isTrue(),
                () -> assertThat(SearchTerms.of(new SearchKeyword("a")).hasNoSearchableWord()).isFalse()
        );
    }
}
