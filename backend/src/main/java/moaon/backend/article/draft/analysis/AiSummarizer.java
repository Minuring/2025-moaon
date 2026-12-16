package moaon.backend.article.draft.analysis;

import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class AiSummarizer {

    private static final int MAX_ATTEMPTS = 2;
    private static final int MIN_CONTENT_LENGTH = 100;

    private final AiSummaryClient aiSummaryClient;
    private final ArticleAnalysisContract contract;
    private final String model;

    public AiSummarizer(
            AiSummaryClient aiSummaryClient,
            ArticleAnalysisContract contract,
            @Value("${gpt.model}") String model
    ) {
        this.aiSummaryClient = aiSummaryClient;
        this.contract = contract;
        this.model = model;
    }

    public Optional<AiSummarization> summarize(String title, String content) {
        if (content.length() < MIN_CONTENT_LENGTH) {
            log.info("본문이 {}자 미만이라 AI 요약을 하지 않습니다. length: {}", MIN_CONTENT_LENGTH, content.length());
            return Optional.empty();
        }

        String userMessage = contract.userMessage(title, content);
        String systemPrompt = contract.systemPrompt();
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                AiSummarization summarization = contract.parse(
                        aiSummaryClient.complete(systemPrompt, userMessage, model));
                log.info("아티클을 요약했습니다. model: {}, attempt: {}", model, attempt);
                return Optional.of(summarization).filter(result -> !result.isBlank());
            } catch (AiNoCostException e) {
                log.warn("토큰 사용량이 한계에 달해 요약에 실패했습니다. model: {}", model);
                return Optional.empty();
            } catch (MalformedAnalysisException | InvalidAnalysisValueException e) {
                log.warn("AI 요약 응답이 계약과 달라 다시 요청합니다. attempt: {}, reason: {}", attempt, e.getMessage());
                systemPrompt = contract.correctionPrompt(e);
            } catch (AiSummaryFailedException e) {
                log.error("AI 요약에 실패했습니다. model:{}, status code: {}, message: {}, attempt: {}",
                        model, e.getResponseStatusCode(), e.getResponseMessage(), attempt);
            } catch (Exception e) {
                log.error("AI 요약 호출에 실패했습니다. attempt: {}", attempt, e);
            }
        }
        return Optional.empty();
    }
}
