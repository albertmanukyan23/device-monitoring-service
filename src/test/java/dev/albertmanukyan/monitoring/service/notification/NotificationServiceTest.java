package dev.albertmanukyan.monitoring.service.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.config.properties.NotificationProperties;
import dev.albertmanukyan.monitoring.dto.notification.NotificationMessage;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import dev.albertmanukyan.monitoring.enums.NotificationStatus;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.NotificationOutbox;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.NotificationOutboxRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

	private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);
	private static final Duration LEASE = Duration.ofMinutes(2);
	private static final Duration RETRY_DELAY = Duration.ofMinutes(1);
	private static final int MAX_ATTEMPTS = 3;
	private static final String ERROR = "smtp down";

	private final Faker faker = new Faker();

	@Mock
	private NotificationOutboxRepository notificationOutboxRepository;

	private NotificationService notificationService;

	@BeforeEach
	void createService() {
		NotificationProperties properties = new NotificationProperties(NotificationChannel.EMAIL, Severity.CRITICAL,
				10, LEASE, MAX_ATTEMPTS, RETRY_DELAY, faker.internet().emailAddress());
		notificationService = new NotificationService(notificationOutboxRepository, properties,
				Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void enqueue_criticalAlert_savesEventForManager() {
		AlertInstance alert = newAlert(newManager(), Severity.CRITICAL);

		notificationService.enqueue(List.of(alert));

		ArgumentCaptor<List<NotificationOutbox>> saved = ArgumentCaptor.captor();
		verify(notificationOutboxRepository).saveAll(saved.capture());
		assertThat(saved.getValue()).singleElement().satisfies(event -> {
			assertThat(event.getRecipient()).isSameAs(alert.getDevice().getManager());
			assertThat(event.getRecipientAddress()).isEqualTo(alert.getDevice().getManager().getEmail());
			assertThat(event.getChannel()).isEqualTo(NotificationChannel.EMAIL);
			assertThat(event.getStatus()).isEqualTo(NotificationStatus.PENDING);
			assertThat(event.getSummary()).contains(alert.getMetricName(), alert.getDevice().getName());
		});
	}

	@Test
	void enqueue_belowThreshold_savesNothing() {
		notificationService.enqueue(List.of(newAlert(newManager(), Severity.HIGH)));

		verify(notificationOutboxRepository, never()).saveAll(any());
	}

	@Test
	void claimMessages_eventsOfOneManager_groupedIntoOneMessage() {
		User firstManager = managerWithId(1L);
		User secondManager = managerWithId(2L);
		List<NotificationOutbox> events = List.of(newEvent(firstManager), newEvent(secondManager),
				newEvent(firstManager));
		when(notificationOutboxRepository.findDueForUpdate(NOW, 10)).thenReturn(events);

		List<NotificationMessage> messages = notificationService.claimMessages();

		assertThat(messages).extracting(NotificationMessage::recipientId).containsExactly(1L, 2L);
		assertThat(messages.getFirst().alertSummaries()).hasSize(2);
		assertThat(events).allSatisfy(event -> {
			assertThat(event.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
			assertThat(event.getLockedUntil()).isEqualTo(NOW.plus(LEASE));
		});
	}

	@Test
	void markFailed_belowMaxAttempts_schedulesRetryWithBackoff() {
		NotificationOutbox event = newEvent(newManager());
		when(notificationOutboxRepository.findAllById(List.of(1L))).thenReturn(List.of(event));

		notificationService.markFailed(List.of(1L), ERROR);
		notificationService.markFailed(List.of(1L), ERROR);

		assertThat(event.getStatus()).isEqualTo(NotificationStatus.PENDING);
		assertThat(event.getAttempts()).isEqualTo(2);
		assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plus(RETRY_DELAY.multipliedBy(2)));
		assertThat(event.getLastError()).isEqualTo(ERROR);
	}

	@Test
	void markFailed_atMaxAttempts_marksFailed() {
		NotificationOutbox event = newEvent(newManager());
		when(notificationOutboxRepository.findAllById(List.of(1L))).thenReturn(List.of(event));

		for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
			notificationService.markFailed(List.of(1L), ERROR);
		}

		assertThat(event.getStatus()).isEqualTo(NotificationStatus.FAILED);
		assertThat(event.getAttempts()).isEqualTo(MAX_ATTEMPTS);
	}

	private NotificationOutbox newEvent(User recipient) {
		return new NotificationOutbox(newAlert(recipient, Severity.CRITICAL), recipient, NotificationChannel.EMAIL,
				faker.lorem().sentence(), NOW);
	}

	private AlertInstance newAlert(User manager, Severity severity) {
		Device device = new Device(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), Map.of(), manager);
		AlertRule rule = new AlertRule(device, "temperature", RuleOperator.GREATER_THAN, BigDecimal.TEN, severity);
		return new AlertInstance(rule, BigDecimal.valueOf(faker.number().numberBetween(11, 100)), NOW);
	}

	private User managerWithId(long id) {
		User manager = mock(User.class);
		when(manager.getId()).thenReturn(id);
		when(manager.getEmail()).thenReturn(faker.internet().emailAddress());
		return manager;
	}

	private User newManager() {
		return new User(faker.name().firstName(), faker.name().lastName(), faker.internet().emailAddress(),
				faker.hashing().sha256());
	}

}
