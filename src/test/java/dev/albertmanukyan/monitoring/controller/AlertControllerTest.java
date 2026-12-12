package dev.albertmanukyan.monitoring.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.albertmanukyan.monitoring.config.TestcontainersConfiguration;
import dev.albertmanukyan.monitoring.dto.response.AlertResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AlertControllerTest {

	private static final String ALERTS_URL = "/api/v1/alerts";
	private static final String ALERT_URL = "/api/v1/alerts/{id}";
	private static final String ALERT_RESOURCE = "Alert";
	private static final String DEVICE_ID_PARAM = "deviceId";
	private static final String STATUS_PARAM = "status";
	private static final String SEVERITY_PARAM = "severity";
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

	private User currentUser;

	@BeforeEach
	void cleanDatabaseAndSaveCurrentUser() {
		notificationOutboxRepository.deleteAll();
		alertInstanceRepository.deleteAll();
		metricRepository.deleteAll();
		alertRuleRepository.deleteAll();
		deviceRepository.deleteAll();
		userRepository.deleteAll();
		currentUser = saveManager();
	}

	@Test
	void list_byDeviceAndStatus_returnsMatchingAlerts() throws Exception {
		Device device = saveDevice();
		AlertInstance openAlert = saveAlert(saveRule(device, Severity.HIGH));
		saveClosedAlert(saveRule(device, Severity.HIGH));
		saveAlert(saveRule(saveDevice(), Severity.HIGH));

		String content = mockMvc.perform(get(ALERTS_URL).with(ownerToken())
						.param(DEVICE_ID_PARAM, device.getId().toString())
						.param(STATUS_PARAM, AlertStatus.OPEN.name()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		PageResponse<AlertResponse> response = jsonMapper.readValue(content, new TypeReference<>() { });
		assertThat(response.content()).extracting(AlertResponse::id).containsExactly(openAlert.getId());
		assertThat(response.totalElements()).isEqualTo(1);
	}

	@Test
	void list_bySeverity_returnsMatchingAlerts() throws Exception {
		Device device = saveDevice();
		AlertInstance critical = saveAlert(saveRule(device, Severity.CRITICAL));
		saveAlert(saveRule(device, Severity.LOW));

		String content = mockMvc.perform(get(ALERTS_URL).with(ownerToken())
						.param(SEVERITY_PARAM, Severity.CRITICAL.name()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		PageResponse<AlertResponse> response = jsonMapper.readValue(content, new TypeReference<>() { });
		assertThat(response.content()).extracting(AlertResponse::id).containsExactly(critical.getId());
	}

	@Test
	void list_unknownStatus_returns400() throws Exception {
		mockMvc.perform(get(ALERTS_URL).with(ownerToken()).param(STATUS_PARAM, FAKER.lorem().word()))
				.andExpect(status().isBadRequest());
	}

	@Test
	void list_withoutToken_returns401() throws Exception {
		mockMvc.perform(get(ALERTS_URL))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.MISSING_OR_INVALID_TOKEN));
	}

	@Test
	void get_existingAlert_returns200() throws Exception {
		AlertRule rule = saveRule(saveDevice(), Severity.HIGH);
		AlertInstance alert = saveClosedAlert(rule);

		String content = mockMvc.perform(get(ALERT_URL, alert.getId()).with(ownerToken()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		AlertResponse response = jsonMapper.readValue(content, AlertResponse.class);
		assertThat(response.id()).isEqualTo(alert.getId());
		assertThat(response.deviceId()).isEqualTo(rule.getDevice().getId());
		assertThat(response.ruleId()).isEqualTo(rule.getId());
		assertThat(response.metricName()).isEqualTo(rule.getMetricName());
		assertThat(response.triggerValue()).isEqualByComparingTo(alert.getTriggerValue());
		assertThat(response.severity()).isEqualTo(Severity.HIGH);
		assertThat(response.status()).isEqualTo(AlertStatus.CLOSED);
		assertThat(response.openedAt()).isEqualTo(alert.getOpenedAt());
		assertThat(response.closedAt()).isEqualTo(alert.getClosedAt());
	}

	@Test
	void get_unknownId_returns404() throws Exception {
		long id = FAKER.number().numberBetween(1_000_000L, 2_000_000L);

		mockMvc.perform(get(ALERT_URL, id).with(ownerToken()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.RESOURCE_NOT_FOUND.formatted(ALERT_RESOURCE, id)));
	}

	@Test
	void get_foreignAlert_returns404() throws Exception {
		AlertInstance foreign = saveAlert(saveRule(saveDevice(saveManager()), Severity.HIGH));

		mockMvc.perform(get(ALERT_URL, foreign.getId()).with(ownerToken()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail")
						.value(ErrorMessages.RESOURCE_NOT_FOUND.formatted(ALERT_RESOURCE, foreign.getId())));
	}

	@Test
	void list_alertsOfSeveralUsers_returnsOnlyOwn() throws Exception {
		AlertInstance own = saveAlert(saveRule(saveDevice(), Severity.HIGH));
		saveAlert(saveRule(saveDevice(saveManager()), Severity.HIGH));

		String content = mockMvc.perform(get(ALERTS_URL).with(ownerToken()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		PageResponse<AlertResponse> response = jsonMapper.readValue(content, new TypeReference<>() { });
		assertThat(response.content()).extracting(AlertResponse::id).containsExactly(own.getId());
	}

	@ParameterizedTest
	@ValueSource(longs = {0, -1})
	void get_nonPositiveId_returns400(long id) throws Exception {
		mockMvc.perform(get(ALERT_URL, id).with(ownerToken()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.id").exists());
	}

	private Device saveDevice() {
		return saveDevice(currentUser);
	}

	private Device saveDevice(User manager) {
		Device device = new Device(FAKER.device().modelName(), FAKER.options().option(DeviceType.class),
				FAKER.address().fullAddress(), Map.of(), manager);
		device.issueApiKey(FAKER.hashing().sha256());
		return deviceRepository.save(device);
	}

	// a distinct threshold per rule keeps several rules of one device clear of the unique condition constraint
	private AlertRule saveRule(Device device, Severity severity) {
		BigDecimal threshold = BigDecimal.valueOf(FAKER.number().numberBetween(1, 1_000_000));
		return alertRuleRepository.save(new AlertRule(device, "temperature", RuleOperator.GREATER_THAN, threshold,
				severity));
	}

	private AlertInstance saveAlert(AlertRule rule) {
		return alertInstanceRepository.save(newAlert(rule));
	}

	private AlertInstance saveClosedAlert(AlertRule rule) {
		AlertInstance alert = newAlert(rule);
		alert.close(alert.getOpenedAt().plus(1, ChronoUnit.MINUTES));
		return alertInstanceRepository.save(alert);
	}

	private static AlertInstance newAlert(AlertRule rule) {
		Instant openedAt = Instant.now().minus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
		return new AlertInstance(rule, rule.getThreshold().add(BigDecimal.ONE), openedAt);
	}

	private JwtRequestPostProcessor ownerToken() {
		return jwt().jwt(token -> token.subject(currentUser.getId().toString()));
	}

	private User saveManager() {
		return userRepository.save(new User(FAKER.name().firstName(), FAKER.name().lastName(),
				FAKER.internet().emailAddress().toLowerCase(Locale.ROOT), FAKER.hashing().sha256()));
	}

}
