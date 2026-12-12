package dev.albertmanukyan.monitoring.mapper;

import dev.albertmanukyan.monitoring.dto.request.CreateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.request.UpdateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.response.AlertRuleResponse;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import org.springframework.stereotype.Component;

@Component
public class AlertRuleMapper {

	public AlertRule toEntity(CreateAlertRuleRequest request, Device device) {
		AlertRule rule = new AlertRule(device, request.metricName(), request.operator(), request.threshold(),
				request.severity());
		rule.setEnabled(request.enabled());
		return rule;
	}

	public void updateEntity(AlertRule rule, UpdateAlertRuleRequest request) {
		rule.setOperator(request.operator());
		rule.setThreshold(request.threshold());
		rule.setSeverity(request.severity());
		rule.setEnabled(request.enabled());
	}

	// reading the id of the lazy device proxy does not trigger a query
	public AlertRuleResponse toResponse(AlertRule rule) {
		return new AlertRuleResponse(rule.getId(), rule.getDevice().getId(), rule.getMetricName(), rule.getOperator(),
				rule.getThreshold(), rule.getSeverity(), rule.isEnabled(), rule.getCreatedAt());
	}

}
