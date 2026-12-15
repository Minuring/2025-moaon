package moaon.backend.article.draft.client;

public class MalformedAnalysisException extends RuntimeException {

    public MalformedAnalysisException(Throwable cause) {
        super("분석 응답이 JSON 형식이 아닙니다.", cause);
    }
}
