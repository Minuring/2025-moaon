package moaon.backend.techStack.domain;

import jakarta.persistence.*;
import java.util.regex.Pattern;
import lombok.*;

@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@EqualsAndHashCode(of = "id")
@ToString
public class TechStack {

    private static final Pattern DOTS = Pattern.compile("\\.");
    private static final Pattern MATCH_KEY_IGNORED = Pattern.compile("[\\s._-]+");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    public TechStack(Long id, String name) {
        this.id = id;
        this.name = normalize(name);
    }

    public TechStack(String name) {
        this(null, name);
    }

    public static TechStack forRegistration(String rawName) {
        return new TechStack(DOTS.matcher(rawName).replaceAll(""));
    }

    public static String matchKey(String name) {
        return MATCH_KEY_IGNORED.matcher(name.strip().toLowerCase()).replaceAll("");
    }

    public static String normalize(String rawName) {
        String[] words = rawName.strip().toLowerCase().split("[\\s_-]+");
        if (words.length == 0) {
            return "";
        }
        StringBuilder result = new StringBuilder(words[0]);
        for (int i = 1; i < words.length; i++) {
            result.append(Character.toUpperCase(words[i].charAt(0)))
                    .append(words[i].substring(1));
        }
        return result.toString();
    }
}
