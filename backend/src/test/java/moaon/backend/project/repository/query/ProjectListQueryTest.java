package moaon.backend.project.repository.query;

import moaon.backend.fixture.Fixtures;
import moaon.backend.global.domain.SearchKeyword;
import moaon.backend.project.ProjectCursor;
import moaon.backend.project.domain.Category;
import moaon.backend.project.domain.ProjectSortType;
import moaon.backend.project.domain.Projects;
import moaon.backend.project.dto.ProjectQueryCondition;
import moaon.backend.techStack.domain.TechStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.List;

import static moaon.backend.global.sql.StatementMatchers.sqlIs;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;

class ProjectListQueryTest {

    private final ProjectQueryExecutor executor = Mockito.mock(ProjectQueryExecutor.class);
    private final ProjectListQuery listQuery = new ProjectListQuery(executor);

    @DisplayName("필터와 검색어가 없으면 project 테이블의 전체 행 수를 센다.")
    @Test
    void countWithoutFilter() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .projectSortType(ProjectSortType.CREATED_AT)
                .limit(20)
                .build();

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchCount(argThat(sqlIs("SELECT COUNT(*) FROM project p")));
    }

    @DisplayName("기술스택·카테고리 필터가 있으면 필터마다 해당 조인 테이블에 행이 있는지 보는 EXISTS 조건으로 센다.")
    @Test
    void countWithFilters() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .techStacks(List.of(new TechStack(7L, "spring")))
                .categories(List.of(new Category(3L, "web")))
                .projectSortType(ProjectSortType.CREATED_AT)
                .limit(20)
                .build();

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchCount(argThat(sqlIs("""
                SELECT COUNT(*) FROM project p
                WHERE EXISTS (SELECT 1 FROM project_tech_stack s WHERE s.project_id = p.id AND s.tech_stack_id = 7)
                AND EXISTS (SELECT 1 FROM project_category c WHERE c.project_id = p.id AND c.category_id = 3)
                """)));
    }

    @DisplayName("검색어가 있으면 단어마다 제목·요약·설명 중 한 곳 이상에 포함하는지 LIKE로 확인한다.")
    @Test
    void countWithSearch() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .search(new SearchKeyword("스프링 트랜잭션"))
                .projectSortType(ProjectSortType.CREATED_AT)
                .limit(20)
                .build();

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchCount(argThat(sqlIs("""
                SELECT COUNT(*) FROM project p
                WHERE (p.title LIKE '%스프링%' OR p.summary LIKE '%스프링%' OR p.description LIKE '%스프링%')
                AND (p.title LIKE '%트랜잭션%' OR p.summary LIKE '%트랜잭션%' OR p.description LIKE '%트랜잭션%')
                """)));
    }

    @DisplayName("최신순이면 created_at·id 내림차순으로 limit(20)보다 1건 많은 21건의 id를 조회한다.")
    @Test
    void findSortedByCreatedAt() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .projectSortType(ProjectSortType.CREATED_AT)
                .limit(20)
                .build();
        Mockito.when(executor.fetchCount(any())).thenReturn(100L);

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT p.id FROM project p
                ORDER BY p.created_at DESC, p.id DESC
                LIMIT 21
                """)));
    }

    @DisplayName("조회수순이고 커서가 있으면 조회수가 커서보다 작거나, 같고 id가 커서보다 작은 행만 조회한다.")
    @Test
    void findSortedByViewsAfterCursor() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .projectSortType(ProjectSortType.VIEWS)
                .cursor(new ProjectCursor<>(10, 5L))
                .limit(20)
                .build();
        Mockito.when(executor.fetchCount(any())).thenReturn(100L);

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT p.id FROM project p
                WHERE (p.views < 10 OR (p.views = 10 AND p.id < 5))
                ORDER BY p.views DESC, p.id DESC
                LIMIT 21
                """)));
    }

    @DisplayName("최신순이고 커서가 있으면 created_at이 커서보다 이르거나, 같고 id가 커서보다 작은 행만 조회한다.")
    @Test
    void findSortedByCreatedAtAfterCursor() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .projectSortType(ProjectSortType.CREATED_AT)
                .cursor(new ProjectCursor<>(LocalDateTime.of(2026, 1, 2, 3, 4, 5), 5L))
                .limit(20)
                .build();
        Mockito.when(executor.fetchCount(any())).thenReturn(100L);

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT p.id FROM project p
                WHERE (p.created_at < '2026-01-02T03:04:05' OR (p.created_at = '2026-01-02T03:04:05' AND p.id < 5))
                ORDER BY p.created_at DESC, p.id DESC
                LIMIT 21
                """)));
    }

    @DisplayName("좋아요순이면 프로젝트별 project_loved_members 행 수·id 내림차순으로 조회한다.")
    @Test
    void findSortedByLoves() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .projectSortType(ProjectSortType.LOVES)
                .limit(20)
                .build();
        Mockito.when(executor.fetchCount(any())).thenReturn(100L);

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT p.id FROM project p
                ORDER BY (SELECT COUNT(*) FROM project_loved_members l WHERE l.project_id = p.id) DESC, p.id DESC
                LIMIT 21
                """)));
    }

    @DisplayName("아티클 수순이면 프로젝트별 article 행 수·id 내림차순으로 조회한다.")
    @Test
    void findSortedByArticleCount() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .projectSortType(ProjectSortType.ARTICLE_COUNT)
                .limit(20)
                .build();
        Mockito.when(executor.fetchCount(any())).thenReturn(100L);

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT p.id FROM project p
                ORDER BY (SELECT COUNT(*) FROM article a WHERE a.project_id = p.id) DESC, p.id DESC
                LIMIT 21
                """)));
    }

    @DisplayName("조건에 맞는 프로젝트 수가 0이면 목록 쿼리를 실행하지 않고, 전체 건수 0인 빈 결과를 돌려준다.")
    @Test
    void findWhenNothingMatched() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .projectSortType(ProjectSortType.CREATED_AT)
                .limit(20)
                .build();
        Mockito.when(executor.fetchCount(any())).thenReturn(0L);

        // when
        Projects projects = listQuery.find(condition);

        // then
        assertAll(
                () -> assertThat(projects.getProjects()).isEmpty(),
                () -> assertThat(projects.getCount()).isZero()
        );
        Mockito.verify(executor, Mockito.never()).fetchIds(any());
    }

    @DisplayName("조회한 id 순서대로 불러온 프로젝트와, 조건에 맞는 프로젝트 수를 전체 건수로 돌려준다.")
    @Test
    void findProjectsWithTotalCount() {
        // given
        ProjectQueryCondition condition = ProjectQueryCondition.builder()
                .projectSortType(ProjectSortType.CREATED_AT)
                .limit(20)
                .build();
        Mockito.when(executor.fetchCount(any())).thenReturn(100L);
        Mockito.when(executor.fetchIds(any())).thenReturn(List.of(3L, 1L));
        Mockito.when(executor.findAllInIdOrder(List.of(3L, 1L))).thenReturn(List.of(
                Fixtures.projectBuilder().id(3L).build(),
                Fixtures.projectBuilder().id(1L).build()));

        // when
        Projects projects = listQuery.find(condition);

        // then
        assertAll(
                () -> assertThat(projects.getProjects()).extracting("id").containsExactly(3L, 1L),
                () -> assertThat(projects.getCount()).isEqualTo(100)
        );
    }
}
