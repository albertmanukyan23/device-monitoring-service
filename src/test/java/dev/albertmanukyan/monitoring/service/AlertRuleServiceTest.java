package dev.albertmanukyan.monitoring.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.request.CreateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.request.UpdateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.response.AlertRuleResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.exception.ConflictException;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.exception.ResourceNotFoundException;
import dev.albertmanukyan.monitoring.mapper.AlertRuleMapper;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.AlertRuleRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class AlertRuleServiceTest {

	private static final String DEVICE_RESOURCE = "Device";
	private static final String RULE_RESOURCE = "Alert rule";
	private static final int FIRST_PAGE = 0;
	private static final int PAGE_SIZE = 20;
	private static final PageRequest FIRST_PAGE_BY_ID = PageRequest.of(FIRST_PAGE, PAGE_SIZE, Sort.by("id"));

	private final Faker faker = new Faker();

	@Mock
	private AlertRuleRepository alertRuleRepository;

	@Mock
	private DeviceService deviceService;

	@Mock
	private AlertService alertService;

	@Mock
	private CurrentUser currentUser;

	private final long userId = faker.number().positive();

	private AlertRuleService alertRuleService;

	@BeforeEach
	void createService() {
		alertRuleService = new AlertRuleService(alertRuleRepository, new AlertRuleMapper(), deviceService,
				alertService, currentUser);
	}

	@Test
	void create_existingDevice_savesRuleForThatDevice() {
		long deviceId = faker.number().randomNumber();
		Device device = newDevice();
		CreateAlertRuleRequest request = new CreateAlertRuleRequest(deviceId, randomMetricName(),
				faker.options().option(RuleOperator.class), randomThreshold(), faker.options().option(Severity.class),
				false);
		when(deviceService.findOwnedDevice(deviceId)).thenReturn(device);
		when(alertRuleRepository.save(any(AlertRule.class))).thenAnswer(invocation -> invocation.getArgument(0));

		alertRuleService.create(request);

		ArgumentCaptor<AlertRule> saved = ArgumentCaptor.forClass(AlertRule.class);
		verify(alertRuleRepository).save(saved.capture());
		assertThat(saved.getValue().getDevice()).isSameAs(device);
		assertThat(saved.getValue().getMetricName()).isEqualTo(request.metricName());
		assertThat(saved.getValue().getOperator()).isEqualTo(request.operator());
		assertThat(saved.getValue().getThreshold()).isEqualTo(request.threshold());
		assertThat(saved.getValue().getSeverity()).isEqualTo(request.severity());
		assertThat(saved.getValue().isEnabled()).isFalse();
	}

	@Test
	void create_unknownDevice_propagatesNotFound() {
		long deviceId = faker.number().randomNumber();
		CreateAlertRuleRequest request = new CreateAlertRuleRequest(deviceId, randomMetricName(),
				RuleOperator.LESS_THAN, randomThreshold(), Severity.MEDIUM, true);
		when(deviceService.findOwnedDevice(deviceId))
				.thenThrow(new ResourceNotFoundException(DEVICE_RESOURCE, deviceId));

		assertThatThrownBy(() -> alertRuleService.create(request))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessage(ErrorMessages.RESOURCE_NOT_FOUND.formatted(DEVICE_RESOURCE, deviceId));

		verify(alertRuleRepository, never()).save(any());
	}

	@Test
	void create_duplicateCondition_throwsConflictAndDoesNotSave() {
		long deviceId = faker.number().randomNumber();
		String metricName = randomMetricName();
		BigDecimal threshold = randomThreshold();
		CreateAlertRuleRequest request = new CreateAlertRuleRequest(deviceId, metricName, RuleOperator.GREATER_THAN,
				threshold, Severity.HIGH, true);
		when(deviceService.findOwnedDevice(deviceId)).thenReturn(newDevice());
		when(alertRuleRepository.existsByDeviceIdAndMetricNameAndOperatorAndThreshold(deviceId, metricName,
				RuleOperator.GREATER_THAN, threshold)).thenReturn(true);

		assertThatThrownBy(() -> alertRuleService.create(request))
				.isInstanceOf(ConflictException.class)
				.hasMessage(ErrorMessages.ALERT_RULE_ALREADY_EXISTS.formatted(metricName, RuleOperator.GREATER_THAN,
						threshold.toPlainString(), deviceId));

		verify(alertRuleRepository, never()).save(any());
	}

	@Test
	void update_existingRule_changesOnlyEditableFields() {
		long id = faker.number().randomNumber();
		Device device = ownedDevice();
		String metricName = randomMetricName();
		AlertRule rule = new AlertRule(device, metricName, RuleOperator.GREATER_THAN, randomThreshold(), Severity.LOW);
		UpdateAlertRuleRequest request = new UpdateAlertRuleRequest(RuleOperator.EQUALS, randomThreshold(),
				Severity.CRITICAL, false);
		when(alertRuleRepository.findForUpdateById(id)).thenReturn(Optional.of(rule));
		when(currentUser.id()).thenReturn(userId);

		AlertRuleResponse response = alertRuleService.update(id, request);

		assertThat(rule.getDevice()).isSameAs(device);
		assertThat(rule.getMetricName()).isEqualTo(metricName);
		assertThat(rule.getOperator()).isEqualTo(RuleOperator.EQUALS);
		assertThat(rule.getThreshold()).isEqualTo(request.threshold());
		assertThat(rule.getSeverity()).isEqualTo(Severity.CRITICAL);
		assertThat(rule.isEnabled()).isFalse();
		assertThat(response.metricName()).isEqualTo(metricName);
	}

	@Test
	void update_disableRule_closesOpenAlert() {
		long id = faker.number().randomNumber();
		AlertRule rule = ownedRule();
		when(alertRuleRepository.findForUpdateById(id)).thenReturn(Optional.of(rule));
		when(currentUser.id()).thenReturn(userId);
		UpdateAlertRuleRequest request = new UpdateAlertRuleRequest(faker.options().option(RuleOperator.class),
				randomThreshold(), faker.options().option(Severity.class), false);

		alertRuleService.update(id, request);

		verify(alertService).closeOpenAlertForRule(id);
	}

	@Test
	void update_enabledRule_keepsOpenAlert() {
		long id = faker.number().randomNumber();
		AlertRule rule = ownedRule();
		when(alertRuleRepository.findForUpdateById(id)).thenReturn(Optional.of(rule));
		when(currentUser.id()).thenReturn(userId);
		UpdateAlertRuleRequest request = new UpdateAlertRuleRequest(faker.options().option(RuleOperator.class),
				randomThreshold(), faker.options().option(Severity.class), true);

		alertRuleService.update(id, request);

		verify(alertService, never()).closeOpenAlertForRule(any());
	}

	@Test
	void delete_existingRule_closesOpenAlertBeforeDeleting() {
		long id = faker.number().randomNumber();
		AlertRule rule = ownedRule();
		when(alertRuleRepository.findForUpdateById(id)).thenReturn(Optional.of(rule));
		when(currentUser.id()).thenReturn(userId);

		alertRuleService.delete(id);

		InOrder inOrder = inOrder(alertService, alertRuleRepository);
		inOrder.verify(alertService).closeOpenAlertForDeletedRule(id);
		inOrder.verify(alertRuleRepository).delete(rule);
	}

	@Test
	void delete_unknownId_throwsNotFound() {
		long id = faker.number().randomNumber();
		when(alertRuleRepository.findForUpdateById(id)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> alertRuleService.delete(id))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessage(ErrorMessages.RESOURCE_NOT_FOUND.formatted(RULE_RESOURCE, id));

		verify(alertRuleRepository, never()).delete(any());
	}

	@Test
	void update_foreignRule_throwsNotFoundAndKeepsAlert() {
		long id = faker.number().randomNumber();
		when(alertRuleRepository.findForUpdateById(id)).thenReturn(Optional.of(newRule()));
		when(currentUser.id()).thenReturn(userId);
		UpdateAlertRuleRequest request = new UpdateAlertRuleRequest(faker.options().option(RuleOperator.class),
				randomThreshold(), faker.options().option(Severity.class), false);

		assertThatThrownBy(() -> alertRuleService.update(id, request))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessage(ErrorMessages.RESOURCE_NOT_FOUND.formatted(RULE_RESOURCE, id));

		verify(alertService, never()).closeOpenAlertForRule(any());
	}

	@Test
	void list_withDeviceId_filtersByDevice() {
		long deviceId = faker.number().randomNumber();
		when(currentUser.id()).thenReturn(userId);
		when(alertRuleRepository.findByDeviceIdAndDeviceManagerId(deviceId, userId, FIRST_PAGE_BY_ID))
				.thenReturn(new PageImpl<>(List.of(newRule()), FIRST_PAGE_BY_ID, 1));

		PageResponse<AlertRuleResponse> response = alertRuleService.list(deviceId, FIRST_PAGE, PAGE_SIZE);

		assertThat(response.totalElements()).isEqualTo(1);
		verify(alertRuleRepository, never()).findByDeviceManagerId(any(), any());
	}

	@Test
	void list_withoutDeviceId_returnsAllRulesOfUser() {
		when(currentUser.id()).thenReturn(userId);
		when(alertRuleRepository.findByDeviceManagerId(userId, FIRST_PAGE_BY_ID))
				.thenReturn(new PageImpl<>(List.of(newRule(), newRule()), FIRST_PAGE_BY_ID, 2));

		PageResponse<AlertRuleResponse> response = alertRuleService.list(null, FIRST_PAGE, PAGE_SIZE);

		assertThat(response.totalElements()).isEqualTo(2);
		verify(alertRuleRepository, never()).findByDeviceIdAndDeviceManagerId(any(), any(), any());
	}

	private Device newDevice() {
		return new Device(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), Map.of(), newManager());
	}

	private Device ownedDevice() {
		User owner = mock(User.class);
		when(owner.getId()).thenReturn(userId);
		return new Device(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), Map.of(), owner);
	}

	private AlertRule newRule() {
		return newRule(newDevice());
	}

	private AlertRule ownedRule() {
		return newRule(ownedDevice());
	}

	private AlertRule newRule(Device device) {
		return new AlertRule(device, randomMetricName(), faker.options().option(RuleOperator.class),
				randomThreshold(), faker.options().option(Severity.class));
	}

	private String randomMetricName() {
		return faker.options().option("temperature", "humidity", "battery_level", "cpu_load");
	}

	private BigDecimal randomThreshold() {
		return BigDecimal.valueOf(faker.number().randomDouble(2, 0, 100));
	}

	private User newManager() {
		return new User(faker.name().firstName(), faker.name().lastName(), faker.internet().emailAddress(),
				faker.hashing().sha256());
	}

}
