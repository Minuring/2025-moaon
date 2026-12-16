package moaon.backend.article.draft.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import java.util.List;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ArticleAnalysisContractTest {

    private final ArticleAnalysisContract contract = new ArticleAnalysisContract();

    @Test
    @DisplayName("쉼표로 구분된 topics, techstacks 응답을 각각 목록으로 변환한다.")
    void parse_commaSeparatedValues() {
        // given
        String content = """
                {
                  "summary": "Jackson 직렬화 문제를 다룹니다.",
                  "sector": "BE",
                  "topics": "TROUBLESHOOTING, CODE_QUALITY",
                  "techstacks": "java,jackson"
                }
                """;

        // when
        AiSummarization summarization = contract.parse(content);

        // then
        assertThat(summarization).isEqualTo(new AiSummarization(
                "Jackson 직렬화 문제를 다룹니다.",
                Sector.BE,
                List.of(Topic.TROUBLESHOOTING, Topic.CODE_QUALITY),
                List.of("java", "jackson")
        ));
    }

    @Test
    @DisplayName("배열로 온 topics, techstacks 응답을 각각 목록으로 변환한다.")
    void parse_arrayValues() {
        // given
        String content = """
                {
                  "summary": "Jackson 직렬화 문제를 다룹니다.",
                  "sector": "BE",
                  "topics": ["TROUBLESHOOTING", "CODE_QUALITY"],
                  "techstacks": ["java", "jackson"]
                }
                """;

        // when
        AiSummarization summarization = contract.parse(content);

        // then
        assertAll(
                () -> assertThat(summarization.topics()).containsExactly(Topic.TROUBLESHOOTING, Topic.CODE_QUALITY),
                () -> assertThat(summarization.techStacks()).containsExactly("java", "jackson")
        );
    }

    @Test
    @DisplayName("소문자로 온 topic 응답(troubleshooting)도 Topic으로 변환한다.")
    void parse_lowerCaseTopic() {
        // given
        String content = """
                {
                  "summary": "요약",
                  "sector": "BE",
                  "topics": "troubleshooting",
                  "techstacks": "java"
                }
                """;

        // when
        AiSummarization summarization = contract.parse(content);

        // then
        assertThat(summarization.topics()).containsExactly(Topic.TROUBLESHOOTING);
    }

    @Test
    @DisplayName("techstacks 응답이 빈 문자열이면 빈 목록으로 변환한다.")
    void parse_emptyTechStacks() {
        // given
        String content = """
                {
                  "summary": "회고 요약",
                  "sector": "BE",
                  "topics": "ETC",
                  "techstacks": ""
                }
                """;

        // when
        AiSummarization summarization = contract.parse(content);

        // then
        assertThat(summarization.techStacks()).isEmpty();
    }

    @Test
    @DisplayName("sector가 NON_TECH면 응답에 기술 스택(git, notion)이 있어도 빈 목록으로 변환한다.")
    void parse_nonTechWithoutTechStacks() {
        // given
        String content = """
                {
                  "summary": "회고 요약",
                  "sector": "NON_TECH",
                  "topics": "RETROSPECTIVE",
                  "techstacks": "git,notion"
                }
                """;

        // when
        AiSummarization summarization = contract.parse(content);

        // then
        assertThat(summarization.techStacks()).isEmpty();
    }

    @Test
    @DisplayName("topics에 같은 값이 두 번(DATABASE, database) 오면 하나로 합친다.")
    void parse_duplicatedTopics() {
        // given
        String content = """
                {
                  "summary": "요약",
                  "sector": "BE",
                  "topics": "DATABASE,database,TESTING",
                  "techstacks": "mysql"
                }
                """;

        // when
        AiSummarization summarization = contract.parse(content);

        // then
        assertThat(summarization.topics()).containsExactly(Topic.DATABASE, Topic.TESTING);
    }

    @ParameterizedTest
    @CsvSource({
            "FE, FE",
            "BE, BE",
            "ANDROID, ANDROID",
            "IOS, IOS",
            "INFRA, INFRA",
            "NON_TECH, NON_TECH"
    })
    @DisplayName("프롬프트가 요구하는 sector 응답값(FE, BE, ANDROID, IOS, INFRA, NON_TECH)을 같은 이름의 Sector로 변환한다.")
    void parse_sectorByPromptName(String sectorInResponse, Sector expected) {
        // given
        String content = """
                {
                  "summary": "요약",
                  "sector": "%s",
                  "topics": "ETC",
                  "techstacks": ""
                }
                """.formatted(sectorInResponse);

        // when
        AiSummarization summarization = contract.parse(content);

        // then
        assertThat(summarization.sector()).isEqualTo(expected);
    }

    @Test
    @DisplayName("목록에 없는 topic(automation)을 받으면 필드(topics)와 값(AUTOMATION)을 담은 예외를 던진다.")
    void parse_invalidTopic() {
        // given
        String response = """
                {"summary": "요약", "sector": "BE", "topics": "automation", "techstacks": ""}
                """;

        // when & then
        assertThatThrownBy(() -> contract.parse(response))
                .isInstanceOfSatisfying(InvalidAnalysisValueException.class, e -> assertAll(
                        () -> assertThat(e.getField()).isEqualTo("topics"),
                        () -> assertThat(e.getValue()).isEqualTo("AUTOMATION")
                ));
    }

    @Test
    @DisplayName("목록에 없는 sector(DevOps)를 받으면 필드(sector)와 값(DEVOPS)을 담은 예외를 던진다.")
    void parse_invalidSector() {
        // given
        String response = """
                {"summary": "요약", "sector": "DevOps", "topics": "", "techstacks": ""}
                """;

        // when & then
        assertThatThrownBy(() -> contract.parse(response))
                .isInstanceOfSatisfying(InvalidAnalysisValueException.class, e -> assertAll(
                        () -> assertThat(e.getField()).isEqualTo("sector"),
                        () -> assertThat(e.getValue()).isEqualTo("DEVOPS")
                ));
    }

    @Test
    @DisplayName("JSON이 아닌 응답(요약할 수 없습니다.)을 받으면 분석 응답 형식 위반 예외를 던진다.")
    void parse_notJson() {
        // given
        String response = "요약할 수 없습니다.";

        // when - then
        assertThatThrownBy(() -> contract.parse(response))
                .isInstanceOf(MalformedAnalysisException.class);
    }

    @Test
    @DisplayName("허용되지 않은 topic(AUTOMATION)으로 실패하면 그 값을 알려 주는 문장을 시스템 프롬프트 뒤에 붙인다.")
    void correctionPrompt_invalidTopic() {
        // given
        InvalidAnalysisValueException error = new InvalidAnalysisValueException("topics", "AUTOMATION");

        // when
        String prompt = contract.correctionPrompt(error);

        // then
        assertThat(prompt).isEqualTo(contract.systemPrompt() + """

                직전 응답은 topics에 허용되지 않은 값(AUTOMATION)을 써서 사용할 수 없었다.
                규칙에 나열된 값만 사용해 다시 출력하라.
                """);
    }

    @Test
    @DisplayName("허용되지 않은 sector(DEVOPS)로 실패하면 그 값을 알려 주는 문장을 시스템 프롬프트 뒤에 붙인다.")
    void correctionPrompt_invalidSector() {
        // given
        InvalidAnalysisValueException error = new InvalidAnalysisValueException("sector", "DEVOPS");

        // when
        String prompt = contract.correctionPrompt(error);

        // then
        assertThat(prompt).isEqualTo(contract.systemPrompt() + """

                직전 응답은 sector에 허용되지 않은 값(DEVOPS)을 써서 사용할 수 없었다.
                규칙에 나열된 값만 사용해 다시 출력하라.
                """);
    }

    @Test
    @DisplayName("JSON이 아니거나 필드가 빠져 실패하면 형식을 지키라는 문장을 시스템 프롬프트 뒤에 붙인다.")
    void correctionPrompt_invalidFormat() {
        // given
        NullPointerException error = new NullPointerException();

        // when
        String prompt = contract.correctionPrompt(error);

        // then
        assertThat(prompt).isEqualTo(contract.systemPrompt() + """

                직전 응답은 지정한 JSON 형식(summary, sector, topics, techstacks)을 지키지 않아 사용할 수 없었다.
                규칙에 나열된 값만 사용해 다시 출력하라.
                """);
    }

    @Test
    @DisplayName("기호·공백으로 표기한 topic(CI/CD, UI/UX improvement)과 sector(NON-TECH)를 enum 이름으로 맞춰 변환한다.")
    void parse_normalizesSymbolsInEnumValues() {
        // given
        String content = """
                {
                  "summary": "요약",
                  "sector": "NON-TECH",
                  "topics": "CI/CD, UI/UX improvement",
                  "techstacks": ""
                }
                """;

        // when
        AiSummarization summarization = contract.parse(content);

        // then
        assertAll(
                () -> assertThat(summarization.sector()).isEqualTo(Sector.NON_TECH),
                () -> assertThat(summarization.topics()).containsExactly(Topic.CI_CD, Topic.UI_UX_IMPROVEMENT)
        );
    }

    @Test
    @DisplayName("사용자 메시지는 제목과 본문을 <article>로 감싸 분석 대상 데이터임을 드러낸다.")
    void userMessage() {
        // when
        String message = contract.userMessage("Git 서브모듈 적용기", "서브모듈을 추가한다.");

        // then
        assertThat(message).isEqualTo("""
                <article>
                제목: Git 서브모듈 적용기

                서브모듈을 추가한다.
                </article>""");
    }
}
