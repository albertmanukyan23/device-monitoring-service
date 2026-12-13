package dev.albertmanukyan.monitoring.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.response.AlertResponse;
import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import net.datafaker.Faker;
import org.junit.jupiter.api.Test;

class AlertMapperTest {

	private final Faker faker = new Faker();

	private final AlertMapper alertMapper = new AlertMapper();

	@Test
	void toResponse_openAlert_copiesAllFields() {
		AlertInstance alert = newAlert();

		AlertResponse response = alertMapper.toResponse(alert);

		assertThat(response.deviceId()).isEqualTo(alert.getDevice().getId());
		assertThat(response.metricName()).isEqualTo(alert.getMetricName());
		assertThat(response.triggerValue()).isEqualTo(alert.getTriggerValue());
		assertThat(response.severity()).isEqualTo(Severity.HIGH);
		assertThat(response.status()).isEqualTo(AlertStatus.OPEN);
		assertThat(response.openedAt()).isEqualTo(alert.getOpenedAt());
		assertThat(response.closedAt()).isNull();
	}

	@Test
	void toResponse_alertOfDeletedRule_hasNoRuleId() {
		AlertInstance alert = newAlert();
		alert.detachRule();

		AlertResponse response = alertMapper.toResponse(alert);

		assertThat(response.ruleId()).isNull();
		assertThat(response.deviceId()).isEqualTo(alert.getDevice().getId());
	}

	private AlertInstance newAlert() {
		Device device = mock(Device.class);
		when(device.getId()).thenReturn(faker.number().randomNumber() + 1);
		AlertRule rule = new AlertRule(device, "temperature", RuleOperator.GREATER_THAN, BigDecimal.TEN, Severity.HIGH);
		return new AlertInstance(rule, BigDecimal.valueOf(faker.number().numberBetween(11, 100)),
				Instant.now().truncatedTo(ChronoUnit.SECONDS));
	}

}
