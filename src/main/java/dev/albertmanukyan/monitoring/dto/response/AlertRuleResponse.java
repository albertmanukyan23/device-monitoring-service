package dev.albertmanukyan.monitoring.dto.response;

import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import java.math.BigDecimal;
import java.time.Instant;

public record AlertRuleResponse(
		Long id,
		Long deviceId,
		String metricName,
		RuleOperator operator,
		BigDecimal threshold,
		Severity severity,
		boolean enabled,
		Instant createdAt) {
}
