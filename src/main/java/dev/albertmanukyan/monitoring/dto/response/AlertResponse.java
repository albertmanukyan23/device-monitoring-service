package dev.albertmanukyan.monitoring.dto.response;

import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.Severity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

public record AlertResponse(
		Long id,
		Long deviceId,
		@Schema(description = "Null once the rule that opened the alert has been deleted")
		Long ruleId,
		String metricName,
		BigDecimal triggerValue,
		Severity severity,
		AlertStatus status,
		Instant openedAt,
		Instant closedAt) {
}
