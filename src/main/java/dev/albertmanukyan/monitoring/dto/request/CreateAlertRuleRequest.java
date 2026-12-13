package dev.albertmanukyan.monitoring.dto.request;

import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateAlertRuleRequest(
		@NotNull @Positive Long deviceId,
		@NotBlank @Size(max = 255)
		@Pattern(regexp = MetricRequest.NAME_PATTERN, message = ErrorMessages.METRIC_NAME_FORMAT)
		String metricName,
		@NotNull RuleOperator operator,
		@NotNull BigDecimal threshold,
		@NotNull Severity severity,
		@NotNull Boolean enabled) {
}
