package moaon.backend.article.repository.query;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

class SqlBuilderTest {

    @DisplayName("템플릿의 {자리}를 slot()으로 넣은 값으로 바꾼다.")
    @Test
    void renderSlots() {
        // when
        String sql = new SqlBuilder().query("SELECT {column} FROM article LIMIT {limit}")
                .slot("column", "a.id")
                .limit(21)
                .render();

        // then
        assertThat(sql).isEqualTo("SELECT a.id FROM article LIMIT 21");
    }

    @DisplayName("값을 넣지 않은 자리가 템플릿에 있으면 render()에서 예외가 발생한다.")
    @Test
    void renderWithMissingSlot() {
        // given
        SqlBuilder.Statement statement = new SqlBuilder().query("SELECT a.id FROM article {where}");

        // when - then
        assertThatThrownBy(statement::render)
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("템플릿에 없는 자리에 값을 넣으면 render()에서 예외가 발생한다.")
    @Test
    void renderWithUnusedSlot() {
        // given
        SqlBuilder.Statement statement = new SqlBuilder().query("SELECT a.id FROM article")
                .slot("where", "WHERE a.id = 1");

        // when - then
        assertThatThrownBy(statement::render)
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("where()로 넣은 조건들을 WHERE 뒤에 AND로 이어 붙인다.")
    @Test
    void whereJoinsConditionsWithAnd() {
        // when
        String sql = new SqlBuilder().query("SELECT a.id FROM article a {where}")
                .where("a.sector = 'BE'")
                .where(List.of("a.clicks > 0", "a.id < 10"))
                .render();

        // then
        assertThat(sql).isEqualTo("SELECT a.id FROM article a WHERE a.sector = 'BE' AND a.clicks > 0 AND a.id < 10");
    }

    @DisplayName("where()에 빈 조건 목록을 넣으면 {where} 자리를 빈 문자열로 채운다.")
    @Test
    void whereWithoutConditions() {
        // when
        String sql = new SqlBuilder().query("SELECT a.id FROM article a {where}")
                .where(List.of())
                .render();

        // then
        assertThat(sql).isEqualTo("SELECT a.id FROM article a ");
    }

    @DisplayName("andConditions()는 조건마다 앞에 AND를 붙여 이어 붙인다.")
    @Test
    void andConditions() {
        // when
        String sql = new SqlBuilder().query("WHERE a.id > 0 {filters}")
                .andConditions("filters", List.of("a.sector = 'BE'", "a.clicks > 0"))
                .render();

        // then
        assertThat(sql).isEqualTo("WHERE a.id > 0 AND a.sector = 'BE' AND a.clicks > 0");
    }

    @DisplayName("andConditions()에 빈 조건 목록을 넣으면 자리를 빈 문자열로 채운다.")
    @Test
    void andConditionsWithoutConditions() {
        // when
        String sql = new SqlBuilder().query("WHERE a.id > 0 {filters}")
                .andConditions("filters", List.of())
                .render();

        // then
        assertThat(sql).isEqualTo("WHERE a.id > 0 ");
    }

    @DisplayName("bind()는 호출 순서대로 :p0, :p1 파라미터 이름을 돌려준다.")
    @Test
    void bind() {
        // given
        SqlBuilder sql = new SqlBuilder();

        // when
        String first = sql.bind("%spring%");
        String second = sql.bind("%jpa%");

        // then
        assertAll(
                () -> assertThat(first).isEqualTo(":p0"),
                () -> assertThat(second).isEqualTo(":p1")
        );
    }

    @DisplayName("subquery()는 하위 Statement를 렌더링한 SQL로 자리를 채운다.")
    @Test
    void subquery() {
        // given
        SqlBuilder sql = new SqlBuilder();
        SqlBuilder.Statement matches = sql.query("SELECT a.id FROM article a {where}")
                .where("a.sector = 'BE'");

        // when
        String rendered = sql.query("SELECT COUNT(*) FROM ({matches}) matched")
                .subquery("matches", matches)
                .render();

        // then
        assertThat(rendered).isEqualTo("SELECT COUNT(*) FROM (SELECT a.id FROM article a WHERE a.sector = 'BE') matched");
    }

    @DisplayName("bind()했지만 SQL에 쓰이지 않은 값은 빼고, SQL에 쓰인 바인딩 값만 돌려준다.")
    @Test
    void usedBoundValues() {
        // given
        SqlBuilder sql = new SqlBuilder();
        sql.bind("unused");
        SqlBuilder.Statement statement = sql.query("SELECT a.id FROM article a WHERE a.title LIKE {title}")
                .slot("title", sql.bind("%jpa%"));

        // when
        Map<String, Object> usedBoundValues = statement.usedBoundValues();

        // then
        assertThat(usedBoundValues).containsExactly(Map.entry("p1", "%jpa%"));
    }

    @DisplayName("문자열로 바꾸면 바인딩 자리에 값을 SQL 리터럴로 넣어 보여준다.")
    @Test
    void toStringInlinesBoundValues() {
        // given
        SqlBuilder sql = new SqlBuilder();
        SqlBuilder.Statement statement = sql.query("SELECT a.id FROM article a WHERE a.title LIKE {title} AND a.id < {id}")
                .slot("title", sql.bind("%jpa%"))
                .slot("id", sql.bind(10L));

        // when
        String displayed = statement.toString();

        // then
        assertThat(displayed).isEqualTo("SELECT a.id FROM article a WHERE a.title LIKE '%jpa%' AND a.id < 10");
    }

    @DisplayName("문자열로 바꿀 때 문자열 바인딩 값의 작은따옴표는 두 번 써서 보여준다.")
    @Test
    void toStringEscapesSingleQuote() {
        // given
        SqlBuilder sql = new SqlBuilder();
        SqlBuilder.Statement statement = sql.query("SELECT a.id FROM article a WHERE a.title = {title}")
                .slot("title", sql.bind("it's"));

        // when
        String displayed = statement.toString();

        // then
        assertThat(displayed).isEqualTo("SELECT a.id FROM article a WHERE a.title = 'it''s'");
    }

    @DisplayName("문자열로 바꾸면 줄바꿈과 연속 공백을 공백 한 칸으로 바꾼다.")
    @Test
    void toStringCollapsesWhitespace() {
        // given
        SqlBuilder.Statement statement = new SqlBuilder().query("""
                SELECT COUNT(*)
                FROM   article
                """);

        // when
        String displayed = statement.toString();

        // then
        assertThat(displayed).isEqualTo("SELECT COUNT(*) FROM article");
    }

    @DisplayName("문자열로 바꿀 때 ( 뒤와 ) 앞의 공백은 지운다.")
    @Test
    void toStringRemovesWhitespaceInsideParentheses() {
        // given
        SqlBuilder.Statement statement = new SqlBuilder().query("""
                SELECT COUNT(*) FROM (
                    SELECT id FROM article
                ) matched
                """);

        // when
        String displayed = statement.toString();

        // then
        assertThat(displayed).isEqualTo("SELECT COUNT(*) FROM (SELECT id FROM article) matched");
    }
}
