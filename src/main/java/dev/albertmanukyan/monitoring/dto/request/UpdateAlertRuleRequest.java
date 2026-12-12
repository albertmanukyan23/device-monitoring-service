package dev.albertmanukyan.monitoring.dto.request;

import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record UpdateAlertRuleRequest(
		@NotNull RuleOperator operator,
		@NotNull BigDecimal threshold,
		@NotNull Severity severity,
		@NotNull Boolean enabled) {
}
