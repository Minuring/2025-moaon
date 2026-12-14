package moaon.backend.article.repository.query;

import org.mockito.ArgumentMatcher;

final class StatementMatchers {

    private StatementMatchers() {
    }

    static ArgumentMatcher<SqlBuilder.Statement> sqlIs(String expectedSqlBlock) {
        String expectedSql = normalizeWhitespace(expectedSqlBlock);
        return new ArgumentMatcher<>() {
            @Override
            public boolean matches(SqlBuilder.Statement statement) {
                return statement.toString().equals(expectedSql);
            }

            @Override
            public String toString() {
                return expectedSql;
            }
        };
    }

    private static String normalizeWhitespace(String sql) {
        return sql.replaceAll("\\s+", " ")
                .replace("( ", "(")
                .replace(" )", ")")
                .trim();
    }
}
