package moaon.backend.techStack.service;

import moaon.backend.article.domain.Article;
import moaon.backend.fixture.Fixtures;
import moaon.backend.fixture.RepositoryHelper;
import moaon.backend.fixture.ServiceLayerTest;
import moaon.backend.project.domain.Project;
import moaon.backend.search.ElasticSearchService;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.TechStackRepository;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.domain.TechStackRegistration;
import moaon.backend.techStack.domain.TechStackRegistrationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.verify;

@ServiceLayerTest
class TechStackAliasServiceMergeTest {

    @Autowired
    private TechStackAliasService techStackAliasService;

    @Autowired
    private RepositoryHelper repositoryHelper;

    @Autowired
    private TechStackRepository techStackRepository;

    @Autowired
    private TechStackRegistrationRepository techStackRegistrationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ElasticSearchService elasticSearchService;

    private TechStack oauth2;
    private TechStack oauth20;

    @BeforeEach
    void setUp() {
        oauth2 = repositoryHelper.save(new TechStack("oauth2"));
        oauth20 = repositoryHelper.save(new TechStack("oauth20"));
        techStackRegistrationRepository.save(new TechStackRegistration(
                oauth20.getId(),
                oauth20.getName(),
                "OAuth 2.0",
                "https://blog.test/1")
        );
    }

    @DisplayName("새로 등록된 기술(oauth20)을 기존 기술(oauth2)로 묶으면, oauth20에 연결된 글은 oauth2에 연결된다.")
    @Test
    void create_movesArticleToTarget() {
        // given
        Article article = repositoryHelper.saveArticle(builder -> builder.techStacks(oauth20));

        // when
        techStackAliasService.create("oauth20", "oauth2");

        // then
        assertThat(techStackIdsOf(article)).containsExactly(oauth2.getId());
    }

    @DisplayName("글이 oauth20과 oauth2에 모두 연결돼 있으면, oauth20을 oauth2로 묶은 뒤 oauth2에 한 번만 연결된다.")
    @Test
    void create_articleAlreadyLinkedToTarget() {
        // given
        Article article = repositoryHelper.saveArticle(builder -> builder.techStacks(oauth20, oauth2));

        // when
        techStackAliasService.create("oauth20", "oauth2");

        // then
        assertThat(techStackIdsOf(article)).containsExactly(oauth2.getId());
    }

    @DisplayName("새로 등록된 기술(oauth20)을 기존 기술(oauth2)로 묶으면, oauth20에 연결된 프로젝트는 oauth2에 연결된다.")
    @Test
    void create_movesProjectToTarget() {
        // given
        Project project = repositoryHelper.save(Fixtures.projectBuilder().techStacks(oauth20).build());

        // when
        techStackAliasService.create("oauth20", "oauth2");

        // then
        assertThat(techStackIdsOf(project)).containsExactly(oauth2.getId());
    }

    @DisplayName("새로 등록된 기술(oauth20)을 기존 기술(oauth2)로 묶으면, oauth20은 기술 목록에서 지워진다.")
    @Test
    void create_deletesMergedTechStack() {
        // when
        techStackAliasService.create("oauth20", "oauth2");

        // then
        assertThat(techStackRepository.findById(oauth20.getId())).isEmpty();
    }

    @DisplayName("새로 등록된 기술(oauth20)을 기존 기술(oauth2)로 묶으면, oauth20에 연결돼 있던 글의 검색 색인을 다시 요청한다.")
    @Test
    void create_requestsIndexOfMovedArticle() {
        // given
        Article article = repositoryHelper.saveArticle(builder -> builder.techStacks(oauth20));

        // when
        techStackAliasService.create("oauth20", "oauth2");

        // then
        verify(elasticSearchService).requestIndex(article.getId());
    }

    @DisplayName("새로 등록된 기술(oauth20)을 기존 기술(oauth2)로 묶으면, oauth20의 등록 이력을 oauth2로 묶음 상태로 표시한다.")
    @Test
    void create_marksRegistrationMerged() {
        // when
        techStackAliasService.create("oauth20", "oauth2");

        // then
        assertThat(techStackRegistrationRepository.findAll())
                .extracting(TechStackRegistration::getStatus, TechStackRegistration::getMergedInto)
                .containsExactly(tuple(TechStackRegistrationStatus.MERGED, "oauth2"));
    }

    private List<Long> techStackIdsOf(Article article) {
        return jdbcTemplate.queryForList(
                "SELECT tech_stack_id FROM article_tech_stack WHERE article_id = ?", Long.class, article.getId());
    }

    private List<Long> techStackIdsOf(Project project) {
        return jdbcTemplate.queryForList(
                "SELECT tech_stack_id FROM project_tech_stack WHERE project_id = ?", Long.class, project.getId());
    }
}
