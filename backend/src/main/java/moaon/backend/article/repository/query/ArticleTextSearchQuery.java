package moaon.backend.article.repository.query;

import moaon.backend.global.sql.SqlBuilder;
import lombok.RequiredArgsConstructor;
import moaon.backend.article.domain.Article;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.article.repository.ArticleSearchResult;
import moaon.backend.global.domain.SearchKeyword;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

import static moaon.backend.article.repository.query.ArticleSqlFragments.*;

@Repository
@RequiredArgsConstructor
public class ArticleTextSearchQuery {

    private static final int ID_COLUMN = 0;
    private static final int SCORE_COLUMN = 1;
    private static final int TOTAL_COLUMN = 2;

    @RequiredArgsConstructor
    private enum Route {
        FILTERED_LIKE("필터 결과가 적은 최신순·클릭순. 필터 인덱스로 좁힌 후보를 원문 LIKE로 확인한다"),
        FILTERED_LIKE_WITH_SCORE("필터 결과가 적은 관련도순. FILTERED_LIKE와 같고, MATCH는 WHERE가 아닌 SELECT에 두어 점수 계산에만 쓴다"),
        FULL_TEXT("필터가 없거나 필터 결과가 많을 때. 전문검색 한 번으로 매칭과 전체 건수(COUNT(*) OVER())를 함께 구한다");

        // 필터 결과가 이보다 많으면 원문 LIKE 확인보다 전문검색에서 출발하는 편이 빠름
        private static final long MAX_ROWS_FILTERED_LIKE_WIN = 50_000;

        private final String description;

        static Route of(ArticleQueryCondition c, LongSupplier filteredCount) {
            if (!c.hasFilter() || filteredCount.getAsLong() > MAX_ROWS_FILTERED_LIKE_WIN) {
                return FULL_TEXT;
            }
            if (c.isSortedByRelevance()) {
                return FILTERED_LIKE_WITH_SCORE;
            }
            return FILTERED_LIKE;
        }
    }

    private final ArticleQueryExecutor executor;
    private final ArticleCountQuery countQuery;

    public ArticleSearchResult search(ArticleQueryCondition c) {
        SearchTerms terms = SearchTerms.of(c.search());
        if (terms.hasNoSearchableWord()) {
            return ArticleSearchResult.empty(0);
        }
        return switch (Route.of(c, () -> countQuery.count(c))) {
            case FILTERED_LIKE -> filteredLikeQuery(c, terms);
            case FILTERED_LIKE_WITH_SCORE -> filteredLikeWithScoreQuery(c, terms);
            case FULL_TEXT -> fullTextQuery(c, terms);
        };
    }

    private ArticleSearchResult filteredLikeQuery(ArticleQueryCondition c, SearchTerms terms) {
        SqlBuilder sql = new SqlBuilder();
        SqlBuilder.Statement matches = sql.query("""
                        SELECT a.id, a.created_at, a.clicks, 0 AS score, COUNT(*) OVER () AS total
                        FROM article a
                        {where}
                        """)
                .where(terms.likeCondition(sql))
                .where(filterWhereClause(c));
        return pageOfMatchesQuery(c, sql, matches);
    }

    private ArticleSearchResult filteredLikeWithScoreQuery(ArticleQueryCondition c, SearchTerms terms) {
        SqlBuilder sql = new SqlBuilder();
        SqlBuilder.Statement matches = sql.query("""
                        SELECT a.id, a.created_at, a.clicks, {score} AS score, COUNT(*) OVER () AS total
                        FROM article a
                        {where}
                        """)
                .slot("score", relevanceScore(sql, terms.fullTextQuery()))
                .where(terms.likeCondition(sql))
                .where(filterWhereClause(c));
        return pageOfMatchesQuery(c, sql, matches);
    }

    private ArticleSearchResult fullTextQuery(ArticleQueryCondition c, SearchTerms terms) {
        SqlBuilder sql = new SqlBuilder();
        SqlBuilder.Statement matches = sql.query("""
                        SELECT a.id, a.created_at, a.clicks, {score} AS score, COUNT(*) OVER () AS total
                        FROM article a
                        WHERE {score} > 0.0 {wholeWords} {filters}
                        """)
                .slot("score", relevanceScore(sql, terms.fullTextQuery()))
                .andConditions("wholeWords", terms.wholeWordLikeConditions(sql))
                .andConditions("filters", filterWhereClause(c));
        return pageOfMatchesQuery(c, sql, matches);
    }

    private ArticleSearchResult pageOfMatchesQuery(ArticleQueryCondition c, SqlBuilder sql, SqlBuilder.Statement matches) {
        SqlBuilder.Statement pageQuery = sql.query("""
                        SELECT x.id, x.score, x.total
                        FROM ({matches}) x
                        {where}
                        ORDER BY {orderBy}
                        LIMIT {limit}
                        """)
                .subquery("matches", matches)
                .where(cursorWhereClause(c.cursor(), c.sortType(), "x"))
                .orderBy(sortDesc(c.sortType(), "x"))
                .limit(c.limitPlusOne());
        List<Object[]> rows = executor.fetchRows(pageQuery);
        boolean firstPage = c.cursor() == null;
        if (rows.isEmpty() && firstPage) {
            return ArticleSearchResult.empty(0);
        }
        if (rows.isEmpty()) {
            SqlBuilder.Statement countQuery = sql.query("""
                            SELECT COUNT(*)
                            FROM ({matches}) matched
                            """)
                    .subquery("matches", matches);
            return ArticleSearchResult.empty(executor.fetchCount(countQuery));
        }
        long matchedCount = ((Number) rows.getFirst()[TOTAL_COLUMN]).longValue();
        return ArticleSearchResult.of(loadWithScores(rows), matchedCount, c.limit(), c.sortType());
    }

    private List<Article> loadWithScores(List<Object[]> idAndScoreRows) {
        Map<Long, Double> scoreById = new LinkedHashMap<>();
        idAndScoreRows.forEach(row -> scoreById.put(
                ((Number) row[ID_COLUMN]).longValue(),
                ((Number) row[SCORE_COLUMN]).doubleValue()));
        List<Article> articles = executor.findAllInIdOrder(List.copyOf(scoreById.keySet()));
        articles.forEach(article -> article.setScore(scoreById.get(article.getId())));
        return articles;
    }

    private static String relevanceScore(SqlBuilder sql, String fullTextQuery) {
        return "MATCH (a.title, a.summary) AGAINST (" + sql.bind(fullTextQuery) + " IN BOOLEAN MODE)";
    }

    record SearchTerms(String fullTextQuery, List<String> twoOrMoreCharWords, List<String> oneCharWords,
                       List<String> wordsSearchedByFirstTwoChars) {

        private static final int NGRAM_SIZE = 2;
        private static final String BLANK = " ";
        private static final String TITLE_OR_SUMMARY_LIKE = "(a.title LIKE %1$s OR a.summary LIKE %1$s)";

        public static SearchTerms of(SearchKeyword searchKeyword) {
            List<String> words = Arrays.stream(searchKeyword.replaceSpecialCharacters(BLANK).trim().split("\\s+"))
                    .filter(word -> !word.isBlank())
                    .map(String::toLowerCase)
                    .toList();
            List<String> booleanModeTerms = new ArrayList<>();
            List<String> twoOrMoreCharWords = new ArrayList<>();
            List<String> oneCharWords = new ArrayList<>();
            List<String> wordsSearchedByFirstTwoChars = new ArrayList<>();
            for (String word : words) {
                if (word.length() < NGRAM_SIZE) {
                    booleanModeTerms.add(word + "*");
                    oneCharWords.add(word);
                    continue;
                }
                twoOrMoreCharWords.add(word);
                if (word.length() == NGRAM_SIZE) {
                    booleanModeTerms.add("+" + word + "*");
                    continue;
                }
                String firstTwoChars = word.substring(0, NGRAM_SIZE);
                booleanModeTerms.add("+" + firstTwoChars);
                wordsSearchedByFirstTwoChars.add(word);
            }
            return new SearchTerms(String.join(BLANK, booleanModeTerms), twoOrMoreCharWords, oneCharWords, wordsSearchedByFirstTwoChars);
        }

        public boolean hasNoSearchableWord() {
            return twoOrMoreCharWords.isEmpty() && oneCharWords.isEmpty();
        }

        public List<String> wholeWordLikeConditions(SqlBuilder sql) {
            return wordsSearchedByFirstTwoChars.stream()
                    .map(word -> titleOrSummaryLike(word, sql))
                    .toList();
        }

        public String likeCondition(SqlBuilder sql) {
            if (twoOrMoreCharWords.isEmpty()) {
                return likeAny(oneCharWords, sql);
            }
            return likeAll(twoOrMoreCharWords, sql);
        }

        private static String likeAll(List<String> words, SqlBuilder sql) {
            return joinLikes(words, " AND ", sql);
        }

        private static String likeAny(List<String> words, SqlBuilder sql) {
            return joinLikes(words, " OR ", sql);
        }

        private static String joinLikes(List<String> words, String operator, SqlBuilder sql) {
            List<String> likes = words.stream()
                    .map(word -> titleOrSummaryLike(word, sql))
                    .toList();
            return "(" + String.join(operator, likes) + ")";
        }

        private static String titleOrSummaryLike(String word, SqlBuilder sql) {
            return TITLE_OR_SUMMARY_LIKE.formatted(sql.bind("%" + word + "%"));
        }
    }
}
