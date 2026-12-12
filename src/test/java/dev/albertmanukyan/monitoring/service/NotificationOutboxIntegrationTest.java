package dev.albertmanukyan.monitoring.service;

import static dev.albertmanukyan.monitoring.config.SecurityConfig.DEVICE_KEY_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.albertmanukyan.monitoring.dto.notification.NotificationMessage;
import dev.albertmanukyan.monitoring.config.TestcontainersConfiguration;
import dev.albertmanukyan.monitoring.dto.request.MetricRequest;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.enums.NotificationStatus;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.AlertInstanceRepository;
import dev.albertmanukyan.monitoring.repository.AlertRuleRepository;
import dev.albertmanukyan.monitoring.repository.DeviceRepository;
import dev.albertmanukyan.monitoring.repository.MetricRepository;
import dev.albertmanukyan.monitoring.repository.NotificationOutboxRepository;
import dev.albertmanukyan.monitoring.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NotificationOutboxIntegrationTest {

	private static final String METRICS_URL = "/api/v1/metrics";
	private static final String TEMPERATURE = "temperature";
	private static final int BATCH_SIZE = 10;
	private static final Faker FAKER = new Faker();

	@MockitoBean
	private JavaMailSender mailSender;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private NotificationService notificationService;

	@Autowired
	private NotificationDispatcher notificationDispatcher;

	@Autowired
	private DeviceKeyService deviceKeyService;

	@Autowired
	private NotificationOutboxRepository notificationOutboxRepository;

	@Autowired
	private AlertInstanceRepository alertInstanceRepository;

	@Autowired
	private MetricRepository metricRepository;

	@Autowired
	private AlertRuleRepository alertRuleRepository;

	@Autowired
	private DeviceRepository deviceRepository;

	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	void cleanDatabase() {
		notificationOutboxRepository.deleteAll();
		alertInstanceRepository.deleteAll();
		metricRepository.deleteAll();
		alertRuleRepository.deleteAll();
		deviceRepository.deleteAll();
		userRepository.deleteAll();
	}

	@Test
	void criticalAlertsOfOneManager_sentAsOneEmail() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		saveRule(device, new BigDecimal("80"), Severity.CRITICAL);
		saveRule(device, new BigDecimal("90"), Severity.CRITICAL);
		saveRule(device, new BigDecimal("70"), Severity.HIGH);

		sendMetric(apiKey, new BigDecimal("95"));
		notificationDispatcher.dispatch();

		ArgumentCaptor<SimpleMailMessage> email = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(email.capture());
		assertThat(email.getValue().getTo()).containsExactly(device.getManager().getEmail());
		assertThat(email.getValue().getSubject()).isEqualTo("2 new device alert(s)");
		assertThat(notificationOutboxRepository.findAll()).hasSize(2)
				.allSatisfy(event -> assertThat(event.getStatus()).isEqualTo(NotificationStatus.SENT));
	}

	@Test
	void parallelClaims_neverShareEvents() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		for (int threshold = 1; threshold <= 2 * BATCH_SIZE; threshold++) {
			saveRule(device, BigDecimal.valueOf(threshold), Severity.CRITICAL);
		}
		sendMetric(apiKey, BigDecimal.valueOf(100));
		CountDownLatch start = new CountDownLatch(1);
		List<Future<List<NotificationMessage>>> claims;

		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			claims = List.of(executor.submit(() -> claimAfter(start)), executor.submit(() -> claimAfter(start)));
			start.countDown();
		}

		Set<Long> first = outboxIds(claims.getFirst().get());
		Set<Long> second = outboxIds(claims.getLast().get());
		assertThat(first).doesNotContainAnyElementsOf(second);
		assertThat(first.size() + second.size()).isEqualTo(2 * BATCH_SIZE);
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

	private Device saveDevice(String apiKey) {
		User manager = userRepository.save(new User(FAKER.name().firstName(), FAKER.name().lastName(),
				FAKER.internet().emailAddress().toLowerCase(Locale.ROOT), FAKER.hashing().sha256()));
		Device device = new Device(FAKER.device().modelName(), FAKER.options().option(DeviceType.class),
				FAKER.address().fullAddress(), Map.of(), manager);
		device.issueApiKey(deviceKeyService.hash(apiKey));
		return deviceRepository.save(device);
	}

}
