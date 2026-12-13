package dev.albertmanukyan.monitoring.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.Metric;
import dev.albertmanukyan.monitoring.model.User;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AlertEvaluationServiceTest {

	private static final String METRIC_NAME = "temperature";
	private static final BigDecimal THRESHOLD = new BigDecimal("80.0");
	private static final BigDecimal VIOLATING_VALUE = new BigDecimal("87.3");
	private static final BigDecimal NORMAL_VALUE = new BigDecimal("75.0");

	private final Faker faker = new Faker();

	@Mock
	private AlertRuleService alertRuleService;

	@Mock
	private AlertService alertService;

	private AlertEvaluationService alertEvaluationService;

	@BeforeEach
	void createService() {
		alertEvaluationService = new AlertEvaluationService(alertRuleService, alertService);
	}

	@Test
	void evaluate_violatedRuleWithoutOpenAlert_opensAlert() {
		Device device = newDevice();
		AlertRule rule = newRule(device);
		Metric metric = newMetric(device, VIOLATING_VALUE);
		when(alertRuleService.findRulesForEvaluation(device.getId(), METRIC_NAME)).thenReturn(List.of(rule));
		when(alertService.findOpenAlertsByRuleId(anyCollection())).thenReturn(new HashMap<>());

		alertEvaluationService.evaluate(metric);

		verify(alertService).openAlerts(List.of(rule), VIOLATING_VALUE, metric.getMeasuredAt());
	}

	@Test
	void evaluate_normalValueWithOpenAlert_closesItAtMeasuredAt() {
		Device device = newDevice();
		AlertRule rule = newRule(device);
		AlertInstance openAlert = new AlertInstance(rule, VIOLATING_VALUE, Instant.now().minus(1, ChronoUnit.HOURS));
		Metric metric = newMetric(device, NORMAL_VALUE);
		when(alertRuleService.findRulesForEvaluation(device.getId(), METRIC_NAME)).thenReturn(List.of(rule));
		when(alertService.findOpenAlertsByRuleId(anyCollection())).thenReturn(singleAlertMap(rule, openAlert));

		alertEvaluationService.evaluate(metric);

		assertThat(openAlert.getStatus()).isEqualTo(AlertStatus.CLOSED);
		assertThat(openAlert.getClosedAt()).isEqualTo(metric.getMeasuredAt());
		verify(alertService, never()).openAlerts(any(), any(), any());
	}

	@Test
	void evaluate_violatedRuleWithOpenAlert_changesNothing() {
		Device device = newDevice();
		AlertRule rule = newRule(device);
		AlertInstance openAlert = new AlertInstance(rule, VIOLATING_VALUE, Instant.now().minus(1, ChronoUnit.HOURS));
		when(alertRuleService.findRulesForEvaluation(device.getId(), METRIC_NAME)).thenReturn(List.of(rule));
		when(alertService.findOpenAlertsByRuleId(anyCollection())).thenReturn(singleAlertMap(rule, openAlert));

		alertEvaluationService.evaluate(newMetric(device, VIOLATING_VALUE.add(BigDecimal.ONE)));

		assertThat(openAlert.getStatus()).isEqualTo(AlertStatus.OPEN);
		assertThat(openAlert.getTriggerValue()).isEqualTo(VIOLATING_VALUE);
		verify(alertService, never()).openAlerts(any(), any(), any());
	}

	@Test
	void evaluate_metricOlderThanLastEvaluated_skipsRule() {
		Device device = newDevice();
		AlertRule rule = newRule(device);
		Metric metric = newMetric(device, VIOLATING_VALUE);
		Instant lastEvaluatedAt = metric.getMeasuredAt().plus(1, ChronoUnit.MINUTES);
		rule.markEvaluated(lastEvaluatedAt);
		when(alertRuleService.findRulesForEvaluation(device.getId(), METRIC_NAME)).thenReturn(List.of(rule));
		when(alertService.findOpenAlertsByRuleId(anyCollection())).thenReturn(new HashMap<>());

		alertEvaluationService.evaluate(metric);

		verify(alertService, never()).openAlerts(any(), any(), any());
		assertThat(rule.getLastEvaluatedAt()).isEqualTo(lastEvaluatedAt);
	}

	@Test
	void evaluate_noMatchingRules_skipsAlertLookup() {
		Device device = newDevice();
		when(alertRuleService.findRulesForEvaluation(device.getId(), METRIC_NAME)).thenReturn(List.of());

		alertEvaluationService.evaluate(newMetric(device, VIOLATING_VALUE));

		verify(alertService, never()).findOpenAlertsByRuleId(anyCollection());
	}

	private Device newDevice() {
		return new Device(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), Map.of(), newManager());
	}

	private static AlertRule newRule(Device device) {
		return new AlertRule(device, METRIC_NAME, RuleOperator.GREATER_THAN, THRESHOLD, Severity.HIGH);
	}

	private static Metric newMetric(Device device, BigDecimal value) {
		return new Metric(device, METRIC_NAME, value, Instant.now().truncatedTo(ChronoUnit.SECONDS));
	}

	// unsaved rules have a null id, which immutable Map.of rejects; HashMap accepts it
	private static Map<Long, AlertInstance> singleAlertMap(AlertRule rule, AlertInstance alert) {
		Map<Long, AlertInstance> alerts = new HashMap<>();
		alerts.put(rule.getId(), alert);
		return alerts;
	}

	private User newManager() {
		return new User(faker.name().firstName(), faker.name().lastName(), faker.internet().emailAddress(),
				faker.hashing().sha256());
	}

}
