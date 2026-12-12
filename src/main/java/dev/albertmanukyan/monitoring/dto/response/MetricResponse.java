package dev.albertmanukyan.monitoring.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record MetricResponse(
		Long id,
		Long deviceId,
		String name,
		BigDecimal value,
		Instant measuredAt) {
}
