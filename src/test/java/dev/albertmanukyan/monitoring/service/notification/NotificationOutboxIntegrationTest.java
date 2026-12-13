package dev.albertmanukyan.monitoring.service.notification;

import static dev.albertmanukyan.monitoring.config.SecurityConfig.DEVICE_KEY_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.albertmanukyan.monitoring.config.IntegrationTest;
import dev.albertmanukyan.monitoring.config.properties.NotificationProperties;
import dev.albertmanukyan.monitoring.dto.notification.NotificationMessage;
import dev.albertmanukyan.monitoring.dto.request.MetricRequest;
import dev.albertmanukyan.monitoring.enums.NotificationStatus;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.service.DeviceKeyService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

class NotificationOutboxIntegrationTest extends IntegrationTest {

	private static final String METRICS_URL = "/api/v1/metrics";
	private static final String TEMPERATURE = "temperature";

	@MockitoBean
	private JavaMailSender mailSender;

	@Autowired
	private NotificationService notificationService;

	@Autowired
	private NotificationDispatcher notificationDispatcher;

	@Autowired
	private DeviceKeyService deviceKeyService;

	@Autowired
	private NotificationProperties notificationProperties;

	@Test
	void criticalAlertsOfOneManager_sentAsOneEmail() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDeviceWithKey(apiKey);
		saveRule(device, new BigDecimal("80"), Severity.CRITICAL);
		saveRule(device, new BigDecimal("90"), Severity.CRITICAL);
		saveRule(device, new BigDecimal("70"), Severity.HIGH);

		sendMetric(apiKey, new BigDecimal("95"));
		notificationDispatcher.dispatch();

		ArgumentCaptor<SimpleMailMessage> email = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(email.capture());
		assertThat(email.getValue().getTo()).containsExactly(device.getManager().getEmail());
		assertThat(email.getValue().getSubject()).isEqualTo("2 new device alert(s)");
		assertThat(notificationOutboxRepository.findAll()).hasSize(2).allSatisfy(event -> {
			assertThat(event.getStatus()).isEqualTo(NotificationStatus.SENT);
			assertThat(event.getSentAt()).isNotNull();
			assertThat(event.getLockedUntil()).isNull();
			assertThat(event.getAttempts()).isZero();
		});
	}

	@Test
	void parallelClaims_neverShareEvents() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDeviceWithKey(apiKey);
		int batchSize = notificationProperties.batchSize();
		for (int threshold = 1; threshold <= 2 * batchSize; threshold++) {
			saveRule(device, BigDecimal.valueOf(threshold), Severity.CRITICAL);
		}
		sendMetric(apiKey, BigDecimal.valueOf(2L * batchSize + 1));
		CountDownLatch start = new CountDownLatch(1);
		List<Future<List<NotificationMessage>>> claims;

		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			claims = List.of(executor.submit(() -> claimAfter(start)), executor.submit(() -> claimAfter(start)));
			start.countDown();
		}

		Set<Long> first = outboxIds(claims.getFirst().get());
		Set<Long> second = outboxIds(claims.getLast().get());
		assertThat(first).doesNotContainAnyElementsOf(second);
		assertThat(first.size() + second.size()).isEqualTo(2 * batchSize);
		assertThat(notificationOutboxRepository.findAll()).allSatisfy(event -> {
			assertThat(event.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
			assertThat(event.getLockedUntil()).isNotNull();
		});
	}

	private List<NotificationMessage> claimAfter(CountDownLatch start) throws InterruptedException {
		start.await();
		return notificationService.claimMessages();
	}

	private static Set<Long> outboxIds(List<NotificationMessage> messages) {
		Set<Long> ids = new HashSet<>();
		messages.forEach(message -> ids.addAll(message.outboxIds()));
		return ids;
	}

	private void sendMetric(String apiKey, BigDecimal value) throws Exception {
		MetricRequest request = new MetricRequest(TEMPERATURE, value, Instant.now().truncatedTo(ChronoUnit.SECONDS));
		mockMvc.perform(post(METRICS_URL).header(DEVICE_KEY_HEADER, apiKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isCreated());
	}

	private void saveRule(Device device, BigDecimal threshold, Severity severity) {
		alertRuleRepository.save(new AlertRule(device, TEMPERATURE, RuleOperator.GREATER_THAN, threshold, severity));
	}

	private Device saveDeviceWithKey(String apiKey) {
		Device device = newDevice(saveManager());
		device.issueApiKey(deviceKeyService.hash(apiKey));
		return deviceRepository.save(device);
	}

}
