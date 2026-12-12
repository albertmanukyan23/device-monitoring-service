package dev.albertmanukyan.monitoring.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.exception.ResourceNotFoundException;
import dev.albertmanukyan.monitoring.mapper.AlertMapper;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.AlertInstanceRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AlertServiceTest {

	private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);

	private final Faker faker = new Faker();

	@Mock
	private AlertInstanceRepository alertInstanceRepository;

	@Mock
	private NotificationService notificationService;

	@Mock
	private CurrentUser currentUser;

	private AlertService alertService;

	@BeforeEach
	void createService() {
		alertService = new AlertService(alertInstanceRepository, new AlertMapper(), notificationService,
				Clock.fixed(NOW, ZoneOffset.UTC), currentUser);
	}

	@Test
	void openAlerts_violatedRules_savesAllInOneCall() {
		AlertRule first = newOpenAlert().getRule();
		AlertRule second = newOpenAlert().getRule();
		BigDecimal triggerValue = BigDecimal.valueOf(faker.number().numberBetween(11, 100));
		when(alertInstanceRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

		alertService.openAlerts(List.of(first, second), triggerValue, NOW);

		ArgumentCaptor<List<AlertInstance>> saved = ArgumentCaptor.captor();
		verify(alertInstanceRepository).saveAll(saved.capture());
		assertThat(saved.getValue()).hasSize(2).allSatisfy(alert -> {
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN);
			assertThat(alert.getTriggerValue()).isEqualTo(triggerValue);
			assertThat(alert.getOpenedAt()).isEqualTo(NOW);
		});
		assertThat(saved.getValue()).extracting(AlertInstance::getRule).containsExactly(first, second);
		verify(notificationService).enqueue(saved.getValue());
	}

	@Test
	void closeOpenAlertsForDevice_closesEachAtClockTime() {
		long deviceId = faker.number().randomNumber();
		AlertInstance first = newOpenAlert();
		AlertInstance second = newOpenAlert();
		when(alertInstanceRepository.findByDeviceIdAndStatus(deviceId, AlertStatus.OPEN))
				.thenReturn(List.of(first, second));

		alertService.closeOpenAlertsForDevice(deviceId);

		assertThat(List.of(first, second)).allSatisfy(alert -> {
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.CLOSED);
			assertThat(alert.getClosedAt()).isEqualTo(NOW);
		});
	}

	@Test
	void closeOpenAlertForRule_openAlert_closesItAtClockTime() {
		long ruleId = faker.number().randomNumber();
		AlertInstance alert = newOpenAlert();
		when(alertInstanceRepository.findByRuleIdAndStatus(ruleId, AlertStatus.OPEN)).thenReturn(Optional.of(alert));

		alertService.closeOpenAlertForRule(ruleId);

		assertThat(alert.getStatus()).isEqualTo(AlertStatus.CLOSED);
		assertThat(alert.getClosedAt()).isEqualTo(NOW);
	}

	@Test
	void closeOpenAlertForDeletedRule_openAlert_closesAndDetachesIt() {
		long ruleId = faker.number().randomNumber();
		AlertInstance alert = newOpenAlert();
		when(alertInstanceRepository.findByRuleIdAndStatus(ruleId, AlertStatus.OPEN)).thenReturn(Optional.of(alert));

		alertService.closeOpenAlertForDeletedRule(ruleId);

		assertThat(alert.getStatus()).isEqualTo(AlertStatus.CLOSED);
		assertThat(alert.getClosedAt()).isEqualTo(NOW);
		assertThat(alert.getRule()).isNull();
	}

	@Test
	void get_unknownOrForeignId_throwsNotFound() {
		long id = faker.number().randomNumber();
		long userId = faker.number().positive();
		when(currentUser.id()).thenReturn(userId);
		when(alertInstanceRepository.findByIdAndDeviceManagerId(id, userId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> alertService.get(id))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessage(ErrorMessages.RESOURCE_NOT_FOUND.formatted("Alert", id));
	}

	private AlertInstance newOpenAlert() {
		Device device = new Device(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), Map.of(), newManager());
		AlertRule rule = new AlertRule(device, "temperature", RuleOperator.GREATER_THAN, BigDecimal.TEN, Severity.HIGH);
		return new AlertInstance(rule, BigDecimal.valueOf(faker.number().numberBetween(11, 100)),
				NOW.minus(1, ChronoUnit.HOURS));
	}

	private User newManager() {
		return new User(faker.name().firstName(), faker.name().lastName(), faker.internet().emailAddress(),
				faker.hashing().sha256());
	}

}
