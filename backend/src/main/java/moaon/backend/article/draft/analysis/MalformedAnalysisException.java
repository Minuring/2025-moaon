package moaon.backend.article.draft.analysis;

public class MalformedAnalysisException extends RuntimeException {

    public MalformedAnalysisException() {
        super("분석 응답에 필요한 필드(summary, sector)가 없습니다.");
    }

    public MalformedAnalysisException(Throwable cause) {
        super("분석 응답이 JSON 형식이 아닙니다.", cause);
    }
}
