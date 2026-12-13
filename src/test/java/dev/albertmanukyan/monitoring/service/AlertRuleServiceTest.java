package dev.albertmanukyan.monitoring.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.request.UpdateAlertRuleRequest;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.mapper.AlertRuleMapper;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.AlertRuleRepository;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AlertRuleServiceTest {

	private final Faker faker = new Faker();

	private final long userId = faker.number().positive();

	@Mock
	private AlertRuleRepository alertRuleRepository;

	@Mock
	private DeviceService deviceService;

	@Mock
	private AlertService alertService;

	@Mock
	private CurrentUser currentUser;

	private AlertRuleService alertRuleService;

	@BeforeEach
	void createService() {
		alertRuleService = new AlertRuleService(alertRuleRepository, new AlertRuleMapper(), deviceService,
				alertService, currentUser);
	}

	@Test
	void update_enabledRule_keepsOpenAlert() {
		long id = faker.number().randomNumber();
		AlertRule rule = ownedRule();
		when(currentUser.id()).thenReturn(userId);
		when(alertRuleRepository.findForUpdateByIdAndDeviceManagerId(id, userId)).thenReturn(Optional.of(rule));
		UpdateAlertRuleRequest request = new UpdateAlertRuleRequest(faker.options().option(RuleOperator.class),
				BigDecimal.valueOf(faker.number().randomDouble(2, 0, 100)), faker.options().option(Severity.class),
				true);

		alertRuleService.update(id, request);

		verify(alertService, never()).closeOpenAlertForRule(any());
	}

	private AlertRule ownedRule() {
		Device device = new Device(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), Map.of(), mock(User.class));
		return new AlertRule(device, "temperature", RuleOperator.GREATER_THAN, BigDecimal.TEN, Severity.HIGH);
	}

}
