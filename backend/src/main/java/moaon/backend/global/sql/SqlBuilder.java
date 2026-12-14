package moaon.backend.global.sql;

import jakarta.persistence.Query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SqlBuilder {

    private static final Pattern SLOT = Pattern.compile("\\{(\\w+)}");
    private static final Pattern BOUND_PARAMETER = Pattern.compile(":(p\\d+)");

    private final Map<String, Object> boundValues = new HashMap<>();

    public Statement query(String template) {
        return new Statement(template);
    }

    public String bind(Object value) {
        String parameterName = "p" + boundValues.size();
        boundValues.put(parameterName, value);
        return ":" + parameterName;
    }

    private static String fillSlots(String template, Map<String, String> valueBySlot) {
        Set<String> usedSlots = new HashSet<>();
        String sql = SLOT.matcher(template).replaceAll(match -> {
            String slot = match.group(1);
            if (!valueBySlot.containsKey(slot)) {
                throw new IllegalArgumentException("값이 없는 자리: {" + slot + "}");
            }
            usedSlots.add(slot);
            return Matcher.quoteReplacement(valueBySlot.get(slot));
        });
        if (!usedSlots.containsAll(valueBySlot.keySet())) {
            throw new IllegalArgumentException("템플릿에 없는 자리가 있다: " + valueBySlot.keySet() + ", 사용: " + usedSlots);
        }
        return sql;
    }

    public class Statement {

        private final String template;
        private final Map<String, String> valueBySlot = new LinkedHashMap<>();
        private final List<String> whereConditions = new ArrayList<>();

        private Statement(String template) {
            this.template = template;
        }

        public Statement slot(String slot, String value) {
            valueBySlot.put(slot, value);
            return this;
        }

        public Statement where(String condition) {
            return where(List.of(condition));
        }

        public Statement where(List<String> conditions) {
            whereConditions.addAll(conditions);
            if (whereConditions.isEmpty()) {
                return slot("where", "");
            }
            return slot("where", "WHERE " + String.join(" AND ", whereConditions));
        }

        public Statement andConditions(String slot, List<String> conditions) {
            if (conditions.isEmpty()) {
                return slot(slot, "");
            }
            return slot(slot, "AND " + String.join(" AND ", conditions));
        }

        public Statement orderBy(String orderBy) {
            return slot("orderBy", orderBy);
        }

        public Statement limit(int rows) {
            return slot("limit", String.valueOf(rows));
        }

        public Statement subquery(String slot, Statement subquery) {
            return slot(slot, subquery.render());
        }

        public String render() {
            return fillSlots(template, valueBySlot);
        }

        public void bindUsedParameters(Query query) {
            usedBoundValues().forEach(query::setParameter);
        }

        public Map<String, Object> usedBoundValues() {
            Map<String, Object> usedBoundValues = new TreeMap<>();
            Matcher usedParameter = BOUND_PARAMETER.matcher(render());
            while (usedParameter.find()) {
                String parameterName = usedParameter.group(1);
                usedBoundValues.put(parameterName, boundValues.get(parameterName));
            }
            return usedBoundValues;
        }

        @Override
        public String toString() {
            String oneLineSql = render().replaceAll("\\s+", " ")
                    .replace("( ", "(")
                    .replace(" )", ")")
                    .trim();
            return BOUND_PARAMETER.matcher(oneLineSql)
                    .replaceAll(parameter -> Matcher.quoteReplacement(displayLiteral(boundValues.get(parameter.group(1)))));
        }

        private static String displayLiteral(Object value) {
            if (value instanceof Number) {
                return value.toString();
            }
            return "'" + String.valueOf(value).replace("'", "''") + "'";
        }
    }
}
