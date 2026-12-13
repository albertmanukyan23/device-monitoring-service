package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Metric;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlertEvaluationService {

	private final AlertRuleService alertRuleService;
	private final AlertService alertService;

	// runs inside the metric's transaction so a metric is never stored without its alerts being updated
	@Transactional(propagation = Propagation.MANDATORY)
	public void evaluate(Metric metric) {
		List<AlertRule> rules = alertRuleService.findRulesForEvaluation(metric.getDevice().getId(), metric.getName());
		if (rules.isEmpty()) {
			return;
		}
		Map<Long, AlertInstance> openAlertsByRuleId = alertService.findOpenAlertsByRuleId(
				rules.stream().map(AlertRule::getId).toList());
		List<AlertRule> rulesToOpen = applyMetric(metric, rules, openAlertsByRuleId);
		if (!rulesToOpen.isEmpty()) {
			alertService.openAlerts(rulesToOpen, metric.getValue(), metric.getMeasuredAt());
		}
	}

	// closes the alerts the metric clears and returns the rules it violates that have no open alert yet
	private static List<AlertRule> applyMetric(
			Metric metric,
			List<AlertRule> rules,
			Map<Long, AlertInstance> openAlertsByRuleId) {
		List<AlertRule> rulesToOpen = new ArrayList<>();
		for (AlertRule rule : rules) {
			if (rule.isStale(metric.getMeasuredAt())) {
				log.debug("Metric {} is older than rule {} last evaluation, skipped", metric.getId(), rule.getId());
				continue;
			}
			rule.markEvaluated(metric.getMeasuredAt());
			if (needsNewAlert(metric, rule, openAlertsByRuleId.get(rule.getId()))) {
				rulesToOpen.add(rule);
			}
		}
		return rulesToOpen;
	}

	private static boolean needsNewAlert(Metric metric, AlertRule rule, AlertInstance openAlert) {
		boolean violated = rule.isViolatedBy(metric.getValue());
		if (!violated && openAlert != null) {
			openAlert.close(metric.getMeasuredAt());
			log.info("Alert {} closed: {} back to normal", openAlert.getId(), metric.getName());
		}
		return violated && openAlert == null;
	}

}
