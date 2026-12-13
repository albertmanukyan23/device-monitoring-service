package dev.albertmanukyan.monitoring.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.albertmanukyan.monitoring.config.IntegrationTest;
import dev.albertmanukyan.monitoring.dto.request.CreateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.request.UpdateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.response.AlertRuleResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import tools.jackson.core.type.TypeReference;

class AlertRuleControllerTest extends IntegrationTest {

	private static final String RULES_URL = "/api/v1/alert-rules";
	private static final String RULE_URL = "/api/v1/alert-rules/{id}";
	private static final String RULE_RESOURCE = "Alert rule";
	private static final String DEVICE_ID_FIELD = "deviceId";
	private static final String METRIC_NAME_FIELD = "metricName";
	private static final String OPERATOR_FIELD = "operator";
	private static final String THRESHOLD_FIELD = "threshold";
	private static final String SEVERITY_FIELD = "severity";
	private static final String ENABLED_FIELD = "enabled";
	private static final String BLANK = " ";
	private static final int SAME_VALUE_WIDER_SCALE = 4;

	private User currentUser;

	@BeforeEach
	void saveCurrentUser() {
		currentUser = saveManager();
	}

	@Test
	void create_validRequest_returns201() throws Exception {
		Device device = saveDevice();
		CreateAlertRuleRequest request = randomCreateRequest(device.getId());

		String content = mockMvc.perform(post(RULES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		AlertRuleResponse response = jsonMapper.readValue(content, AlertRuleResponse.class);
		assertThat(response.id()).isNotNull();
		assertThat(response.deviceId()).isEqualTo(device.getId());
		assertThat(response.metricName()).isEqualTo(request.metricName());
		assertThat(response.operator()).isEqualTo(request.operator());
		assertThat(response.threshold()).isEqualByComparingTo(request.threshold());
		assertThat(response.severity()).isEqualTo(request.severity());
		assertThat(response.enabled()).isEqualTo(request.enabled());
		assertThat(response.createdAt()).isNotNull();
		assertThat(alertRuleRepository.existsById(response.id())).isTrue();
	}

	@Test
	void create_unknownDevice_returns404() throws Exception {
		long deviceId = unknownId();

		mockMvc.perform(post(RULES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomCreateRequest(deviceId))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.RESOURCE_NOT_FOUND.formatted("Device", deviceId)));

		assertThat(alertRuleRepository.count()).isZero();
	}

	@Test
	void create_forInactiveDevice_returns201() throws Exception {
		Device device = newDevice(currentUser);
		device.deactivate();
		deviceRepository.save(device);

		mockMvc.perform(post(RULES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomCreateRequest(device.getId()))))
				.andExpect(status().isCreated());
	}

	@ParameterizedTest(name = "{1}")
	@MethodSource("invalidCreateRequests")
	void create_invalidBody_returns400(CreateAlertRuleRequest request, String invalidField) throws Exception {
		mockMvc.perform(post(RULES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.VALIDATION_FAILED))
				.andExpect(jsonPath("$.errors." + invalidField).exists());

		assertThat(alertRuleRepository.count()).isZero();
	}

	@Test
	void create_metricNameNotSnakeCase_returnsFormatMessage() throws Exception {
		String notSnakeCaseMetricName = randomMetricName().toUpperCase(Locale.ROOT);
		CreateAlertRuleRequest request = new CreateAlertRuleRequest(saveDevice().getId(), notSnakeCaseMetricName,
				RuleOperator.GREATER_THAN, randomThreshold(), Severity.HIGH, true);

		mockMvc.perform(post(RULES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors." + METRIC_NAME_FIELD).value(ErrorMessages.METRIC_NAME_FORMAT));
	}

	@Test
	void create_unknownOperator_returns400() throws Exception {
		String body = """
				{"deviceId": %d, "metricName": "%s", "operator": "NOT_EQUALS", "threshold": %s,
				"severity": "HIGH", "enabled": true}
				""".formatted(saveDevice().getId(), randomMetricName(), randomThreshold());

		mockMvc.perform(post(RULES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isBadRequest());

		assertThat(alertRuleRepository.count()).isZero();
	}

	@Test
	void create_sameConditionWithOtherScale_returns409() throws Exception {
		AlertRule existing = saveRule(saveDevice());
		// widening the scale never rounds; UNNECESSARY makes that explicit and fails loudly if it ever would
		BigDecimal sameThreshold = existing.getThreshold()
				.setScale(SAME_VALUE_WIDER_SCALE, RoundingMode.UNNECESSARY);
		CreateAlertRuleRequest request = new CreateAlertRuleRequest(existing.getDevice().getId(),
				existing.getMetricName(), existing.getOperator(), sameThreshold, FAKER.options().option(Severity.class),
				true);

		mockMvc.perform(post(RULES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.ALERT_RULE_ALREADY_EXISTS.formatted(
						request.metricName(), request.operator(), sameThreshold.toPlainString(), request.deviceId())));

		assertThat(alertRuleRepository.count()).isEqualTo(1);
	}

	@Test
	void create_sameMetricWithOtherThreshold_returns201() throws Exception {
		AlertRule existing = saveRule(saveDevice());
		CreateAlertRuleRequest request = new CreateAlertRuleRequest(existing.getDevice().getId(),
				existing.getMetricName(), existing.getOperator(), existing.getThreshold().add(BigDecimal.TEN),
				FAKER.options().option(Severity.class), true);

		mockMvc.perform(post(RULES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isCreated());

		assertThat(alertRuleRepository.count()).isEqualTo(2);
	}

	@Test
	void update_toConditionOfAnotherRule_returns409() throws Exception {
		Device device = saveDevice();
		AlertRule existing = saveRule(device);
		AlertRule updated = alertRuleRepository.save(new AlertRule(device, existing.getMetricName(),
				existing.getOperator(), existing.getThreshold().add(BigDecimal.TEN), existing.getSeverity()));
		UpdateAlertRuleRequest request = new UpdateAlertRuleRequest(existing.getOperator(), existing.getThreshold(),
				FAKER.options().option(Severity.class), true);

		mockMvc.perform(put(RULE_URL, updated.getId()).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.ALERT_RULE_ALREADY_EXISTS.formatted(
						existing.getMetricName(), existing.getOperator(), existing.getThreshold().toPlainString(),
						device.getId())));

		AlertRule unchanged = alertRuleRepository.findById(updated.getId()).orElseThrow();
		assertThat(unchanged.getThreshold()).isEqualByComparingTo(updated.getThreshold());
		assertThat(unchanged.getSeverity()).isEqualTo(updated.getSeverity());
	}

	@Test
	void get_existingRule_returns200() throws Exception {
		AlertRule rule = saveRule(saveDevice());

		String content = mockMvc.perform(get(RULE_URL, rule.getId()).with(ownerToken()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		AlertRuleResponse response = jsonMapper.readValue(content, AlertRuleResponse.class);
		assertThat(response.id()).isEqualTo(rule.getId());
		assertThat(response.deviceId()).isEqualTo(rule.getDevice().getId());
		assertThat(response.metricName()).isEqualTo(rule.getMetricName());
		assertThat(response.threshold()).isEqualByComparingTo(rule.getThreshold());
	}

	@ParameterizedTest
	@MethodSource("idMethods")
	void idEndpoint_unknownId_returns404(HttpMethod method) throws Exception {
		long id = unknownId();

		mockMvc.perform(request(method, RULE_URL, id).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomUpdateRequest())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.RESOURCE_NOT_FOUND.formatted(RULE_RESOURCE, id)));
	}

	@ParameterizedTest(name = "{0} with id {1}")
	@MethodSource("nonPositiveIdRequests")
	void idEndpoint_nonPositiveId_returns400(HttpMethod method, long id) throws Exception {
		mockMvc.perform(request(method, RULE_URL, id).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomUpdateRequest())))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.id").exists());
	}

	@ParameterizedTest
	@ValueSource(longs = {0, -1})
	void list_nonPositiveDeviceId_returns400(long deviceId) throws Exception {
		mockMvc.perform(get(RULES_URL).with(ownerToken()).param(DEVICE_ID_FIELD, String.valueOf(deviceId)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors." + DEVICE_ID_FIELD).exists());
	}

	@Test
	void list_byDevice_returnsOnlyThatDevicesRules() throws Exception {
		Device device = saveDevice();
		Device otherDevice = saveDevice();
		AlertRule first = saveRule(device);
		AlertRule second = saveRule(device);
		saveRule(otherDevice);

		String content = mockMvc.perform(get(RULES_URL).with(ownerToken())
						.param(DEVICE_ID_FIELD, device.getId().toString()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		PageResponse<AlertRuleResponse> response = jsonMapper.readValue(content, new TypeReference<>() { });
		assertThat(response.content()).extracting(AlertRuleResponse::id)
				.containsExactly(first.getId(), second.getId());
		assertThat(response.totalElements()).isEqualTo(2);
	}

	@Test
	void update_existingRule_changesFieldsButKeepsDeviceAndMetric() throws Exception {
		AlertRule rule = saveRule(saveDevice());
		UpdateAlertRuleRequest request = new UpdateAlertRuleRequest(FAKER.options().option(RuleOperator.class),
				randomThreshold(), FAKER.options().option(Severity.class), false);

		String content = mockMvc.perform(put(RULE_URL, rule.getId()).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		AlertRuleResponse response = jsonMapper.readValue(content, AlertRuleResponse.class);
		assertThat(response.deviceId()).isEqualTo(rule.getDevice().getId());
		assertThat(response.metricName()).isEqualTo(rule.getMetricName());
		assertThat(response.operator()).isEqualTo(request.operator());
		assertThat(response.threshold()).isEqualByComparingTo(request.threshold());
		assertThat(response.severity()).isEqualTo(request.severity());
		assertThat(response.enabled()).isFalse();
		AlertRule updated = alertRuleRepository.findById(rule.getId()).orElseThrow();
		assertThat(updated.getDevice().getId()).isEqualTo(rule.getDevice().getId());
		assertThat(updated.getMetricName()).isEqualTo(rule.getMetricName());
		assertThat(updated.getOperator()).isEqualTo(request.operator());
		assertThat(updated.getThreshold()).isEqualByComparingTo(request.threshold());
		assertThat(updated.getSeverity()).isEqualTo(request.severity());
		assertThat(updated.isEnabled()).isFalse();
	}

	@ParameterizedTest(name = "{1}")
	@MethodSource("invalidUpdateRequests")
	void update_invalidBody_returns400(UpdateAlertRuleRequest request, String invalidField) throws Exception {
		AlertRule rule = saveRule(saveDevice());

		mockMvc.perform(put(RULE_URL, rule.getId()).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors." + invalidField).exists());

		AlertRule unchanged = alertRuleRepository.findById(rule.getId()).orElseThrow();
		assertThat(unchanged.getOperator()).isEqualTo(rule.getOperator());
		assertThat(unchanged.getThreshold()).isEqualByComparingTo(rule.getThreshold());
		assertThat(unchanged.getSeverity()).isEqualTo(rule.getSeverity());
		assertThat(unchanged.isEnabled()).isTrue();
	}

	@Test
	void update_disableRule_closesOpenAlert() throws Exception {
		AlertRule rule = saveRule(saveDevice());
		AlertInstance alert = saveOpenAlert(rule);
		UpdateAlertRuleRequest request = new UpdateAlertRuleRequest(rule.getOperator(), rule.getThreshold(),
				rule.getSeverity(), false);
		Instant requestedAt = Instant.now();

		mockMvc.perform(put(RULE_URL, rule.getId()).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isOk());

		AlertInstance closed = alertInstanceRepository.findById(alert.getId()).orElseThrow();
		assertThat(closed.getStatus()).isEqualTo(AlertStatus.CLOSED);
		assertThat(closed.getClosedAt()).isBetween(requestedAt, Instant.now());
	}

	@Test
	void delete_ruleWithOpenAlert_removesRuleAndKeepsClosedAlert() throws Exception {
		AlertRule rule = saveRule(saveDevice());
		AlertInstance alert = saveOpenAlert(rule);
		Instant requestedAt = Instant.now();

		mockMvc.perform(delete(RULE_URL, rule.getId()).with(ownerToken()))
				.andExpect(status().isNoContent());

		assertThat(alertRuleRepository.existsById(rule.getId())).isFalse();
		AlertInstance kept = alertInstanceRepository.findById(alert.getId()).orElseThrow();
		assertThat(kept.getStatus()).isEqualTo(AlertStatus.CLOSED);
		assertThat(kept.getClosedAt()).isBetween(requestedAt, Instant.now());
		assertThat(kept.getRule()).isNull();
	}

	@Test
	void create_forForeignDevice_returns404() throws Exception {
		Long deviceId = saveForeignDevice().getId();

		mockMvc.perform(post(RULES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomCreateRequest(deviceId))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.RESOURCE_NOT_FOUND.formatted("Device", deviceId)));

		assertThat(alertRuleRepository.count()).isZero();
	}

	@ParameterizedTest
	@MethodSource("idMethods")
	void idEndpoint_foreignRule_returns404AndKeepsIt(HttpMethod method) throws Exception {
		AlertRule foreign = saveRule(saveForeignDevice());

		mockMvc.perform(request(method, RULE_URL, foreign.getId()).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomUpdateRequest())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail")
						.value(ErrorMessages.RESOURCE_NOT_FOUND.formatted(RULE_RESOURCE, foreign.getId())));

		assertThat(alertRuleRepository.findById(foreign.getId()).orElseThrow().getThreshold())
				.isEqualByComparingTo(foreign.getThreshold());
	}

	@Test
	void list_byForeignDevice_returnsEmptyPage() throws Exception {
		Device foreign = saveForeignDevice();
		saveRule(foreign);
		saveRule(saveDevice());

		String content = mockMvc.perform(get(RULES_URL).with(ownerToken())
						.param(DEVICE_ID_FIELD, foreign.getId().toString()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		PageResponse<AlertRuleResponse> response = jsonMapper.readValue(content, new TypeReference<>() { });
		assertThat(response.content()).isEmpty();
	}

	@Test
	void list_withoutToken_returns401() throws Exception {
		mockMvc.perform(get(RULES_URL))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.MISSING_OR_INVALID_TOKEN));
	}

	private Device saveDevice() {
		return saveDevice(currentUser);
	}

	private Device saveForeignDevice() {
		return saveDevice(saveManager());
	}

	private AlertInstance saveOpenAlert(AlertRule rule) {
		return alertInstanceRepository.save(new AlertInstance(rule, rule.getThreshold().add(BigDecimal.ONE),
				Instant.now().minus(1, ChronoUnit.HOURS)));
	}

	private AlertRule saveRule(Device device) {
		return alertRuleRepository.save(new AlertRule(device, randomMetricName(),
				FAKER.options().option(RuleOperator.class), randomThreshold(), FAKER.options().option(Severity.class)));
	}

	private static CreateAlertRuleRequest randomCreateRequest(Long deviceId) {
		return new CreateAlertRuleRequest(deviceId, randomMetricName(), FAKER.options().option(RuleOperator.class),
				randomThreshold(), FAKER.options().option(Severity.class), FAKER.bool().bool());
	}

	private static UpdateAlertRuleRequest randomUpdateRequest() {
		return new UpdateAlertRuleRequest(FAKER.options().option(RuleOperator.class), randomThreshold(),
				FAKER.options().option(Severity.class), FAKER.bool().bool());
	}

	private static String randomMetricName() {
		return FAKER.options().option("temperature", "humidity", "battery_level", "cpu_load");
	}

	private static BigDecimal randomThreshold() {
		return BigDecimal.valueOf(FAKER.number().randomDouble(2, 0, 100));
	}

	private static Stream<Arguments> invalidCreateRequests() {
		long deviceId = FAKER.number().randomNumber();
		long nonPositiveDeviceId = 0L;
		String metricName = randomMetricName();
		String tooLongMetricName = FAKER.lorem().characters(256);
		String notSnakeCaseMetricName = metricName.toUpperCase(Locale.ROOT);
		RuleOperator operator = FAKER.options().option(RuleOperator.class);
		BigDecimal threshold = randomThreshold();
		Severity severity = FAKER.options().option(Severity.class);
		return Stream.of(
				Arguments.of(new CreateAlertRuleRequest(null, metricName, operator, threshold, severity, true),
						DEVICE_ID_FIELD),
				Arguments.of(new CreateAlertRuleRequest(nonPositiveDeviceId, metricName, operator, threshold,
						severity, true), DEVICE_ID_FIELD),
				Arguments.of(new CreateAlertRuleRequest(deviceId, BLANK, operator, threshold, severity, true),
						METRIC_NAME_FIELD),
				Arguments.of(new CreateAlertRuleRequest(deviceId, tooLongMetricName, operator, threshold, severity,
						true), METRIC_NAME_FIELD),
				Arguments.of(new CreateAlertRuleRequest(deviceId, notSnakeCaseMetricName, operator, threshold,
						severity, true), METRIC_NAME_FIELD),
				Arguments.of(new CreateAlertRuleRequest(deviceId, metricName, null, threshold, severity, true),
						OPERATOR_FIELD),
				Arguments.of(new CreateAlertRuleRequest(deviceId, metricName, operator, null, severity, true),
						THRESHOLD_FIELD),
				Arguments.of(new CreateAlertRuleRequest(deviceId, metricName, operator, threshold, null, true),
						SEVERITY_FIELD),
				Arguments.of(new CreateAlertRuleRequest(deviceId, metricName, operator, threshold, severity, null),
						ENABLED_FIELD));
	}

	private static Stream<Arguments> invalidUpdateRequests() {
		RuleOperator operator = FAKER.options().option(RuleOperator.class);
		BigDecimal threshold = randomThreshold();
		Severity severity = FAKER.options().option(Severity.class);
		return Stream.of(
				Arguments.of(new UpdateAlertRuleRequest(null, threshold, severity, true), OPERATOR_FIELD),
				Arguments.of(new UpdateAlertRuleRequest(operator, null, severity, true), THRESHOLD_FIELD),
				Arguments.of(new UpdateAlertRuleRequest(operator, threshold, null, true), SEVERITY_FIELD),
				Arguments.of(new UpdateAlertRuleRequest(operator, threshold, severity, null), ENABLED_FIELD));
	}

	private static Stream<HttpMethod> idMethods() {
		return Stream.of(HttpMethod.GET, HttpMethod.PUT, HttpMethod.DELETE);
	}

	private static Stream<Arguments> nonPositiveIdRequests() {
		return Stream.of(0L, -1L).flatMap(id -> idMethods().map(method -> Arguments.of(method, id)));
	}

	private JwtRequestPostProcessor ownerToken() {
		return jwt().jwt(token -> token.subject(currentUser.getId().toString()));
	}

}
