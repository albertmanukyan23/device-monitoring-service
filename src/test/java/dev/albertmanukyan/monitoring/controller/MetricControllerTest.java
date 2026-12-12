package dev.albertmanukyan.monitoring.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static dev.albertmanukyan.monitoring.config.SecurityConfig.DEVICE_KEY_HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.albertmanukyan.monitoring.config.TestcontainersConfiguration;
import dev.albertmanukyan.monitoring.dto.request.MetricRequest;
import dev.albertmanukyan.monitoring.dto.response.MetricResponse;
import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.AlertInstanceRepository;
import dev.albertmanukyan.monitoring.repository.AlertRuleRepository;
import dev.albertmanukyan.monitoring.repository.DeviceRepository;
import dev.albertmanukyan.monitoring.repository.MetricRepository;
import dev.albertmanukyan.monitoring.repository.NotificationOutboxRepository;
import dev.albertmanukyan.monitoring.repository.UserRepository;
import dev.albertmanukyan.monitoring.service.DeviceKeyService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MetricControllerTest {

	private static final String METRICS_URL = "/api/v1/metrics";
	private static final String DEVICES_URL = "/api/v1/devices";
	private static final String NAME_FIELD = "name";
	private static final String VALUE_FIELD = "value";
	private static final String MEASURED_AT_FIELD = "measuredAt";
	private static final String BLANK = " ";
	private static final String TEMPERATURE = "temperature";
	private static final String HUMIDITY = "humidity";
	private static final int CONCURRENT_REQUESTS = 10;
	private static final String BEARER_PREFIX = "Bearer ";
	private static final Faker FAKER = new Faker();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private DeviceRepository deviceRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private AlertRuleRepository alertRuleRepository;

	@Autowired
	private MetricRepository metricRepository;

	@Autowired
	private NotificationOutboxRepository notificationOutboxRepository;

	@Autowired
	private AlertInstanceRepository alertInstanceRepository;

	@Autowired
	private DeviceKeyService deviceKeyService;

	@Autowired
	private JwtEncoder jwtEncoder;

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
	void record_validMetric_returns201AndStoresIt() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		MetricRequest request = randomMetricRequest();

		String content = mockMvc.perform(post(METRICS_URL).header(DEVICE_KEY_HEADER, apiKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		MetricResponse response = jsonMapper.readValue(content, MetricResponse.class);
		assertThat(response.id()).isNotNull();
		assertThat(response.deviceId()).isEqualTo(device.getId());
		assertThat(response.name()).isEqualTo(request.name());
		assertThat(response.value()).isEqualByComparingTo(request.value());
		assertThat(response.measuredAt()).isEqualTo(request.measuredAt());
		assertThat(metricRepository.count()).isEqualTo(1);
	}

	@Test
	void record_withoutKey_returns401() throws Exception {
		saveDevice(deviceKeyService.generateKey());

		mockMvc.perform(post(METRICS_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomMetricRequest())))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.MISSING_OR_INVALID_DEVICE_KEY));

		assertThat(metricRepository.count()).isZero();
	}

	@Test
	void record_unknownKey_returns401() throws Exception {
		saveDevice(deviceKeyService.generateKey());

		mockMvc.perform(post(METRICS_URL).header(DEVICE_KEY_HEADER, deviceKeyService.generateKey())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomMetricRequest())))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.MISSING_OR_INVALID_DEVICE_KEY));

		assertThat(metricRepository.count()).isZero();
	}

	@Test
	void record_operatorToken_returns401() throws Exception {
		saveDevice(deviceKeyService.generateKey());
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.subject(String.valueOf(FAKER.number().positive()))
				.expiresAt(Instant.now().plus(1, ChronoUnit.HOURS))
				.build();
		String operatorToken = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
				claims)).getTokenValue();

		mockMvc.perform(post(METRICS_URL).header(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + operatorToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomMetricRequest())))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.MISSING_OR_INVALID_DEVICE_KEY));

		assertThat(metricRepository.count()).isZero();
		mockMvc.perform(get(DEVICES_URL).header(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + operatorToken))
				.andExpect(status().isOk());
	}

	@Test
	void record_inactiveDevice_returns409() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = newDevice(apiKey);
		device.deactivate();
		deviceRepository.save(device);

		mockMvc.perform(post(METRICS_URL).header(DEVICE_KEY_HEADER, apiKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomMetricRequest())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.DEVICE_INACTIVE.formatted(device.getId())));

		assertThat(metricRepository.count()).isZero();
	}

	@ParameterizedTest(name = "{1}")
	@MethodSource("invalidMetricRequests")
	void record_invalidBody_returns400(MetricRequest request, String invalidField) throws Exception {
		String apiKey = deviceKeyService.generateKey();
		saveDevice(apiKey);

		mockMvc.perform(post(METRICS_URL).header(DEVICE_KEY_HEADER, apiKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.VALIDATION_FAILED))
				.andExpect(jsonPath("$.errors." + invalidField).exists());

		assertThat(metricRepository.count()).isZero();
	}

	@Test
	void referenceScenario_highThenNormal_opensThenClosesAlert() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		AlertRule rule = saveRule(device, TEMPERATURE, new BigDecimal("80.0"), Severity.HIGH);
		Instant firstMeasuredAt = Instant.now().minus(10, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);
		Instant secondMeasuredAt = firstMeasuredAt.plus(5, ChronoUnit.MINUTES);

		sendMetric(apiKey, new MetricRequest(TEMPERATURE, new BigDecimal("87.3"), firstMeasuredAt));

		assertThat(alertInstanceRepository.findAll()).singleElement().satisfies(alert -> {
			assertThat(alert.getRule().getId()).isEqualTo(rule.getId());
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN);
			assertThat(alert.getTriggerValue()).isEqualByComparingTo("87.3");
			assertThat(alert.getSeverity()).isEqualTo(Severity.HIGH);
			assertThat(alert.getOpenedAt()).isEqualTo(firstMeasuredAt);
		});

		sendMetric(apiKey, new MetricRequest(TEMPERATURE, new BigDecimal("75.0"), secondMeasuredAt));

		assertThat(alertInstanceRepository.findAll()).singleElement().satisfies(alert -> {
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.CLOSED);
			assertThat(alert.getClosedAt()).isEqualTo(secondMeasuredAt);
		});
	}

	@Test
	void repeatedViolation_keepsSingleOpenAlert() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		BigDecimal threshold = randomValue();
		BigDecimal firstViolation = threshold.add(BigDecimal.ONE);
		saveRule(device, TEMPERATURE, threshold, Severity.HIGH);

		sendMetric(apiKey, new MetricRequest(TEMPERATURE, firstViolation, randomPastInstant()));
		sendMetric(apiKey, new MetricRequest(TEMPERATURE, threshold.add(BigDecimal.TEN), randomPastInstant()));

		assertThat(alertInstanceRepository.findAll()).singleElement().satisfies(alert -> {
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN);
			assertThat(alert.getTriggerValue()).isEqualByComparingTo(firstViolation);
		});
	}

	@Test
	void lateNormalReading_keepsAlertOpen() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		BigDecimal threshold = randomValue();
		saveRule(device, TEMPERATURE, threshold, Severity.HIGH);
		Instant latest = Instant.now().minus(5, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);
		Instant earlier = latest.minus(5, ChronoUnit.MINUTES);

		sendMetric(apiKey, new MetricRequest(TEMPERATURE, threshold.add(BigDecimal.ONE), latest));
		sendMetric(apiKey, new MetricRequest(TEMPERATURE, threshold.subtract(BigDecimal.ONE), earlier));

		assertThat(alertInstanceRepository.findAll()).singleElement().satisfies(alert -> {
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN);
			assertThat(alert.getOpenedAt()).isEqualTo(latest);
		});
		assertThat(metricRepository.count()).isEqualTo(2);
	}

	@Test
	void lateViolatingReading_opensNoAlert() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		BigDecimal threshold = randomValue();
		saveRule(device, TEMPERATURE, threshold, Severity.HIGH);
		Instant latest = Instant.now().minus(5, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);
		Instant earlier = latest.minus(5, ChronoUnit.MINUTES);

		sendMetric(apiKey, new MetricRequest(TEMPERATURE, threshold.subtract(BigDecimal.ONE), latest));
		sendMetric(apiKey, new MetricRequest(TEMPERATURE, threshold.add(BigDecimal.ONE), earlier));

		assertThat(alertInstanceRepository.count()).isZero();
		assertThat(metricRepository.count()).isEqualTo(2);
	}

	@Test
	void disabledRule_opensNoAlert() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		BigDecimal threshold = randomValue();
		AlertRule rule = new AlertRule(device, TEMPERATURE, RuleOperator.GREATER_THAN, threshold, Severity.HIGH);
		rule.setEnabled(false);
		alertRuleRepository.save(rule);

		sendMetric(apiKey, new MetricRequest(TEMPERATURE, threshold.add(BigDecimal.ONE), randomPastInstant()));

		assertThat(alertInstanceRepository.count()).isZero();
	}

	@Test
	void otherMetricName_opensNoAlert() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		BigDecimal threshold = randomValue();
		saveRule(device, TEMPERATURE, threshold, Severity.HIGH);

		sendMetric(apiKey, new MetricRequest(HUMIDITY, threshold.add(BigDecimal.ONE), randomPastInstant()));

		assertThat(alertInstanceRepository.count()).isZero();
	}

	@Test
	void tieredRules_bothViolated_openTwoAlerts() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		saveRule(device, TEMPERATURE, new BigDecimal("80.0"), Severity.HIGH);
		saveRule(device, TEMPERATURE, new BigDecimal("95.0"), Severity.CRITICAL);

		sendMetric(apiKey, new MetricRequest(TEMPERATURE, new BigDecimal("97.0"), randomPastInstant()));

		assertThat(alertInstanceRepository.findAll())
				.allSatisfy(alert -> assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN))
				.extracting(AlertInstance::getSeverity)
				.containsExactlyInAnyOrder(Severity.HIGH, Severity.CRITICAL);
	}

	@Test
	void concurrentViolations_openSingleAlert() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		Device device = saveDevice(apiKey);
		BigDecimal threshold = randomValue();
		BigDecimal violatingValue = threshold.add(BigDecimal.ONE);
		saveRule(device, TEMPERATURE, threshold, Severity.HIGH);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Integer>> statuses = new ArrayList<>();

		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			for (int request = 0; request < CONCURRENT_REQUESTS; request++) {
				MetricRequest metric = new MetricRequest(TEMPERATURE, violatingValue, randomPastInstant());
				statuses.add(executor.submit(() -> {
					start.await();
					return postMetric(apiKey, metric);
				}));
			}
			start.countDown();
		}

		for (Future<Integer> status : statuses) {
			assertThat(status.get()).isEqualTo(HttpStatus.CREATED.value());
		}
		assertThat(alertInstanceRepository.findAll()).singleElement()
				.satisfies(alert -> assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN));
	}

	@Test
	void deviceKey_onManagementEndpoint_returns401() throws Exception {
		String apiKey = deviceKeyService.generateKey();
		saveDevice(apiKey);

		mockMvc.perform(get(DEVICES_URL).header(DEVICE_KEY_HEADER, apiKey))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.MISSING_OR_INVALID_TOKEN));
	}

	private Device saveDevice(String apiKey) {
		return deviceRepository.save(newDevice(apiKey));
	}

	private AlertRule saveRule(Device device, String metricName, BigDecimal threshold, Severity severity) {
		return alertRuleRepository.save(new AlertRule(device, metricName, RuleOperator.GREATER_THAN, threshold,
				severity));
	}

	private void sendMetric(String apiKey, MetricRequest request) throws Exception {
		assertThat(postMetric(apiKey, request)).isEqualTo(HttpStatus.CREATED.value());
	}

	private int postMetric(String apiKey, MetricRequest request) throws Exception {
		return mockMvc.perform(post(METRICS_URL).header(DEVICE_KEY_HEADER, apiKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andReturn().getResponse().getStatus();
	}

	private Device newDevice(String apiKey) {
		Device device = new Device(FAKER.device().modelName(), FAKER.options().option(DeviceType.class),
				FAKER.address().fullAddress(), Map.of(), saveManager());
		device.issueApiKey(deviceKeyService.hash(apiKey));
		return device;
	}

	private static MetricRequest randomMetricRequest() {
		return new MetricRequest(randomMetricName(), randomValue(), randomPastInstant());
	}

	private static String randomMetricName() {
		return FAKER.options().option("temperature", "humidity", "battery_level", "cpu_load");
	}

	private static BigDecimal randomValue() {
		return BigDecimal.valueOf(FAKER.number().randomDouble(2, 0, 100));
	}

	private static Instant randomPastInstant() {
		return FAKER.timeAndDate().past(1, TimeUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
	}

	private static Stream<Arguments> invalidMetricRequests() {
		String name = randomMetricName();
		BigDecimal value = randomValue();
		Instant measuredAt = randomPastInstant();
		String tooLongName = FAKER.lorem().characters(256);
		String notSnakeCaseName = name.toUpperCase(Locale.ROOT);
		Instant futureInstant = Instant.now().plus(1, ChronoUnit.DAYS);
		return Stream.of(
				Arguments.of(new MetricRequest(BLANK, value, measuredAt), NAME_FIELD),
				Arguments.of(new MetricRequest(tooLongName, value, measuredAt), NAME_FIELD),
				Arguments.of(new MetricRequest(notSnakeCaseName, value, measuredAt), NAME_FIELD),
				Arguments.of(new MetricRequest(name, null, measuredAt), VALUE_FIELD),
				Arguments.of(new MetricRequest(name, value, null), MEASURED_AT_FIELD),
				Arguments.of(new MetricRequest(name, value, futureInstant), MEASURED_AT_FIELD));
	}

	private User saveManager() {
		return userRepository.save(new User(FAKER.name().firstName(), FAKER.name().lastName(),
				FAKER.internet().emailAddress().toLowerCase(Locale.ROOT), FAKER.hashing().sha256()));
	}

}
