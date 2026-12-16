package moaon.backend.article.draft.analysis;

import lombok.Getter;

@Getter
public class InvalidAnalysisValueException extends RuntimeException {

    private final String field;
    private final String value;

    public InvalidAnalysisValueException(String field, String value) {
        super("%s에 허용되지 않은 값입니다: %s".formatted(field, value));
        this.field = field;
        this.value = value;
    }
}
