package dev.albertmanukyan.monitoring.mapper;

import dev.albertmanukyan.monitoring.dto.response.AlertResponse;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import org.springframework.stereotype.Component;

@Component
public class AlertMapper {

	// ids of the lazy device and rule proxies are read without loading them
	public AlertResponse toResponse(AlertInstance alert) {
		Long ruleId = alert.getRule() == null ? null : alert.getRule().getId();
		return new AlertResponse(alert.getId(), alert.getDevice().getId(), ruleId, alert.getMetricName(),
				alert.getTriggerValue(), alert.getSeverity(), alert.getStatus(), alert.getOpenedAt(),
				alert.getClosedAt());
	}

}
