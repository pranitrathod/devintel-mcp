package devintel.validation;

import java.util.Map;

public record StatementPlan(String sql, Map<String, Object> parameters, String explanation) {}
