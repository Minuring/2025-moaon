package moaon.backend.article.draft.client;

import lombok.extern.slf4j.Slf4j;
import moaon.backend.member.Member;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class AiSummarizer {

    private static final int MAX_ATTEMPTS = 2;
    private static final int MIN_CONTENT_LENGTH = 200;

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

    public AiSummarization summarize(String title, String content, Member member) {
        if (member.isCrawlCountOvered()) {
            log.info("사용자 하루 토큰 횟수 한계입니다. memberId: {}", member.getId());
            return AiSummarization.nothing();
        }
        if (content == null || content.length() < MIN_CONTENT_LENGTH) {
            log.info("본문이 {}자 미만이라 AI 요약을 하지 않습니다. length: {}", MIN_CONTENT_LENGTH,
                    content == null ? 0 : content.length());
            return AiSummarization.nothing();
        }

        String systemPrompt = contract.systemPrompt();
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            String llmContent;
            try {
                llmContent = aiSummaryClient.complete(systemPrompt, contract.userMessage(title, content), model);
            } catch (AiNoCostException e) {
                log.warn("토큰 사용량이 한계에 달해 요약에 실패했습니다. model: {}", model);
                return AiSummarization.nothing();
            } catch (AiSummaryFailedException e) {
                log.error("AI 요약에 실패했습니다. model:{}, status code: {}, message: {}, attempt: {}",
                        model, e.getResponseStatusCode(), e.getResponseMessage(), attempt);
                continue;
            } catch (Exception e) {
                log.error("AI 요약 호출에 실패했습니다. attempt: {}", attempt, e);
                continue;
            }

            try {
                AiSummarization summarization = contract.parse(llmContent);
                log.info("아티클을 요약했습니다. model: {}, memberId: {}, attempt: {}", model, member.getId(), attempt);
                return summarization;
            } catch (Exception e) {
                log.warn("AI 요약 응답이 계약과 달라 다시 요청합니다. attempt: {}, reason: {}", attempt, e.getMessage());
                systemPrompt = contract.correctionPrompt(e);
            }
        }
        return AiSummarization.nothing();
    }
}
