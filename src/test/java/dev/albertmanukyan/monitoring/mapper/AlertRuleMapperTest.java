package dev.albertmanukyan.monitoring.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.request.CreateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.request.UpdateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.response.AlertRuleResponse;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import java.math.BigDecimal;
import net.datafaker.Faker;
import org.junit.jupiter.api.Test;

class AlertRuleMapperTest {

	private static final String METRIC_NAME = "temperature";

	private final Faker faker = new Faker();

	private final AlertRuleMapper alertRuleMapper = new AlertRuleMapper();

	@Test
	void toEntityAndResponse_copyAllFields() {
		Device device = deviceWithId();
		CreateAlertRuleRequest request = new CreateAlertRuleRequest(device.getId(), METRIC_NAME,
				faker.options().option(RuleOperator.class), randomThreshold(), faker.options().option(Severity.class),
				false);

		AlertRuleResponse response = alertRuleMapper.toResponse(alertRuleMapper.toEntity(request, device));

		assertThat(response.deviceId()).isEqualTo(device.getId());
		assertThat(response.metricName()).isEqualTo(METRIC_NAME);
		assertThat(response.operator()).isEqualTo(request.operator());
		assertThat(response.threshold()).isEqualTo(request.threshold());
		assertThat(response.severity()).isEqualTo(request.severity());
		assertThat(response.enabled()).isFalse();
	}

	@Test
	void updateEntity_changesConditionButKeepsDeviceAndMetric() {
		Device device = deviceWithId();
		AlertRule rule = new AlertRule(device, METRIC_NAME, RuleOperator.GREATER_THAN, randomThreshold(),
				Severity.LOW);
		UpdateAlertRuleRequest request = new UpdateAlertRuleRequest(RuleOperator.EQUALS, randomThreshold(),
				Severity.CRITICAL, false);

		alertRuleMapper.updateEntity(rule, request);

		assertThat(rule.getOperator()).isEqualTo(RuleOperator.EQUALS);
		assertThat(rule.getThreshold()).isEqualTo(request.threshold());
		assertThat(rule.getSeverity()).isEqualTo(Severity.CRITICAL);
		assertThat(rule.isEnabled()).isFalse();
		assertThat(rule.getDevice()).isSameAs(device);
		assertThat(rule.getMetricName()).isEqualTo(METRIC_NAME);
	}

	private BigDecimal randomThreshold() {
		return BigDecimal.valueOf(faker.number().randomDouble(2, 0, 100));
	}

	private Device deviceWithId() {
		Device device = mock(Device.class);
		when(device.getId()).thenReturn(faker.number().randomNumber() + 1);
		return device;
	}

}
