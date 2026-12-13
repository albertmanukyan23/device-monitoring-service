package dev.albertmanukyan.monitoring.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.albertmanukyan.monitoring.config.IntegrationTest;
import dev.albertmanukyan.monitoring.dto.request.DeviceRequest;
import dev.albertmanukyan.monitoring.dto.response.DeviceResponse;
import dev.albertmanukyan.monitoring.dto.response.ManagerResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.dto.response.RegisteredDeviceResponse;
import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.DeviceStatus;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.service.DeviceKeyService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import tools.jackson.core.type.TypeReference;

class DeviceControllerTest extends IntegrationTest {

	private static final String DEVICES_URL = "/api/v1/devices";
	private static final String DEVICE_URL = "/api/v1/devices/{id}";
	private static final String ACTIVATE_URL = "/api/v1/devices/{id}/activate";
	private static final String DEACTIVATE_URL = "/api/v1/devices/{id}/deactivate";
	private static final String DEVICE_RESOURCE = "Device";
	private static final String NAME_FIELD = "name";
	private static final String TYPE_FIELD = "type";
	private static final String LOCATION_FIELD = "location";
	private static final String ATTRIBUTES_FIELD = "attributes";
	private static final String BLANK = " ";

	@Autowired
	private DeviceKeyService deviceKeyService;

	private User currentUser;

	@BeforeEach
	void saveCurrentUser() {
		currentUser = saveManager();
	}

	@Test
	void create_validRequest_returns201ActiveDevice() throws Exception {
		DeviceRequest request = randomDeviceRequest();

		String content = mockMvc.perform(post(DEVICES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.manager.passwordHash").doesNotExist())
				.andReturn().getResponse().getContentAsString();

		RegisteredDeviceResponse response = jsonMapper.readValue(content, RegisteredDeviceResponse.class);
		assertThat(response.id()).isNotNull();
		assertThat(response.name()).isEqualTo(request.name());
		assertThat(response.type()).isEqualTo(request.type());
		assertThat(response.location()).isEqualTo(request.location());
		assertThat(response.attributes()).isEqualTo(request.attributes());
		assertThat(response.status()).isEqualTo(DeviceStatus.ACTIVE);
		assertThat(response.createdAt()).isNotNull();
		assertThat(response.manager()).isEqualTo(new ManagerResponse(currentUser.getId(), currentUser.getName(),
				currentUser.getSurname(), currentUser.getEmail()));
		assertThat(response.apiKey()).startsWith(DeviceKeyService.KEY_PREFIX);
		Device saved = deviceRepository.findById(response.id()).orElseThrow();
		assertThat(saved.getName()).isEqualTo(request.name());
		assertThat(saved.getType()).isEqualTo(request.type());
		assertThat(saved.getLocation()).isEqualTo(request.location());
		assertThat(saved.getAttributes()).isEqualTo(request.attributes());
		assertThat(saved.getStatus()).isEqualTo(DeviceStatus.ACTIVE);
		assertThat(saved.getManager().getId()).isEqualTo(currentUser.getId());
		assertThat(saved.getCreatedAt()).isEqualTo(response.createdAt());
		assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
		assertThat(saved.getApiKeyHash()).isEqualTo(deviceKeyService.hash(response.apiKey()));
	}

	@Test
	void create_withoutAttributes_returnsEmptyAttributes() throws Exception {
		DeviceRequest request = new DeviceRequest(FAKER.device().modelName(), FAKER.options().option(DeviceType.class),
				FAKER.address().fullAddress(), null);

		String content = mockMvc.perform(post(DEVICES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		assertThat(jsonMapper.readValue(content, DeviceResponse.class).attributes()).isEmpty();
	}

	@Test
	void create_nonNumericSubject_returns401() throws Exception {
		mockMvc.perform(post(DEVICES_URL).with(jwt().jwt(token -> token.subject(FAKER.lorem().word())))
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomDeviceRequest())))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.INVALID_TOKEN_SUBJECT));

		assertThat(deviceRepository.count()).isZero();
	}

	@Test
	void create_unknownSubject_returns401() throws Exception {
		mockMvc.perform(post(DEVICES_URL).with(jwt().jwt(token -> token.subject(String.valueOf(unknownId()))))
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomDeviceRequest())))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.INVALID_TOKEN_SUBJECT));

		assertThat(deviceRepository.count()).isZero();
	}

	@ParameterizedTest(name = "{1}")
	@MethodSource("invalidDeviceRequests")
	void create_invalidBody_returns400(DeviceRequest request, String invalidField) throws Exception {
		mockMvc.perform(post(DEVICES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.VALIDATION_FAILED))
				.andExpect(jsonPath("$.errors", hasKey(startsWith(invalidField))));

		assertThat(deviceRepository.count()).isZero();
	}

	@Test
	void create_unknownType_returns400() throws Exception {
		String body = """
				{"name": "%s", "type": "ROUTER", "location": "%s"}
				""".formatted(FAKER.device().modelName(), FAKER.address().city());

		mockMvc.perform(post(DEVICES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isBadRequest());

		assertThat(deviceRepository.count()).isZero();
	}

	@Test
	void create_malformedJson_returns400() throws Exception {
		mockMvc.perform(post(DEVICES_URL).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":"))
				.andExpect(status().isBadRequest());

		assertThat(deviceRepository.count()).isZero();
	}

	@Test
	void get_existingDevice_returns200() throws Exception {
		Device device = saveDevice();

		String content = mockMvc.perform(get(DEVICE_URL, device.getId()).with(ownerToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.apiKey").doesNotExist())
				.andReturn().getResponse().getContentAsString();

		DeviceResponse response = jsonMapper.readValue(content, DeviceResponse.class);
		assertThat(response.id()).isEqualTo(device.getId());
		assertThat(response.name()).isEqualTo(device.getName());
		assertThat(response.attributes()).isEqualTo(device.getAttributes());
		assertThat(response.manager().id()).isEqualTo(device.getManager().getId());
	}

	@ParameterizedTest(name = "{0} {1}")
	@MethodSource("idEndpoints")
	void idEndpoint_unknownId_returns404(HttpMethod method, String url) throws Exception {
		long id = unknownId();

		mockMvc.perform(request(method, url, id).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomDeviceRequest())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.RESOURCE_NOT_FOUND.formatted(DEVICE_RESOURCE, id)));
	}

	@Test
	void get_nonNumericId_returns400() throws Exception {
		mockMvc.perform(get(DEVICE_URL, FAKER.lorem().word()).with(ownerToken()))
				.andExpect(status().isBadRequest());
	}

	@ParameterizedTest(name = "{0} {1} with id {2}")
	@MethodSource("nonPositiveIdRequests")
	void idEndpoint_nonPositiveId_returns400(HttpMethod method, String url, long id) throws Exception {
		mockMvc.perform(request(method, url, id).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomDeviceRequest())))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.id").exists());
	}

	@Test
	void list_secondPage_returnsPageMetadata() throws Exception {
		saveDevice();
		saveDevice();
		Device last = saveDevice();

		String content = mockMvc.perform(get(DEVICES_URL).with(ownerToken())
						.param("page", "1")
						.param("size", "2"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		PageResponse<DeviceResponse> response = jsonMapper.readValue(content, new TypeReference<>() { });
		assertThat(response.content()).extracting(DeviceResponse::id).containsExactly(last.getId());
		assertThat(response.content().getFirst().manager().id()).isEqualTo(last.getManager().getId());
		assertThat(response.page()).isEqualTo(1);
		assertThat(response.size()).isEqualTo(2);
		assertThat(response.totalElements()).isEqualTo(3);
		assertThat(response.totalPages()).isEqualTo(2);
	}

	@ParameterizedTest(name = "{0}={1}")
	@CsvSource({"page, -1", "size, 0", "size, 101"})
	void list_invalidPaging_returns400(String parameter, String value) throws Exception {
		mockMvc.perform(get(DEVICES_URL).with(ownerToken()).param(parameter, value))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors", hasKey(parameter)));
	}

	@Test
	void update_existingDevice_replacesFields() throws Exception {
		Device device = saveDevice();
		DeviceRequest request = randomDeviceRequest();

		String content = mockMvc.perform(put(DEVICE_URL, device.getId()).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		DeviceResponse response = jsonMapper.readValue(content, DeviceResponse.class);
		assertThat(response.id()).isEqualTo(device.getId());
		assertThat(response.name()).isEqualTo(request.name());
		assertThat(response.type()).isEqualTo(request.type());
		assertThat(response.location()).isEqualTo(request.location());
		assertThat(response.attributes()).isEqualTo(request.attributes());
		Device updated = deviceRepository.findById(device.getId()).orElseThrow();
		assertThat(updated.getName()).isEqualTo(request.name());
		assertThat(updated.getType()).isEqualTo(request.type());
		assertThat(updated.getLocation()).isEqualTo(request.location());
		assertThat(updated.getAttributes()).isEqualTo(request.attributes());
		assertThat(updated.getStatus()).isEqualTo(DeviceStatus.ACTIVE);
		assertThat(updated.getManager().getId()).isEqualTo(currentUser.getId());
		assertThat(updated.getApiKeyHash()).isEqualTo(device.getApiKeyHash());
		assertThat(updated.getCreatedAt()).isEqualTo(device.getCreatedAt());
		assertThat(updated.getUpdatedAt()).isAfter(device.getCreatedAt());
	}

	@Test
	void update_invalidBody_returns400() throws Exception {
		Device device = saveDevice();
		DeviceRequest request = new DeviceRequest(BLANK, FAKER.options().option(DeviceType.class),
				FAKER.address().fullAddress(), null);

		mockMvc.perform(put(DEVICE_URL, device.getId()).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors." + NAME_FIELD).exists());

		assertThat(deviceRepository.findById(device.getId()).orElseThrow().getName()).isEqualTo(device.getName());
	}

	@Test
	void deactivate_deviceWithOpenAlert_returnsInactiveAndClosesAlert() throws Exception {
		Device device = saveDevice();
		AlertRule rule = alertRuleRepository.save(new AlertRule(device, FAKER.lorem().word().toLowerCase(Locale.ROOT),
				RuleOperator.GREATER_THAN, BigDecimal.TEN, Severity.HIGH));
		AlertInstance alert = alertInstanceRepository.save(new AlertInstance(rule, BigDecimal.valueOf(20),
				Instant.now().minus(1, ChronoUnit.HOURS)));
		Instant requestedAt = Instant.now();

		mockMvc.perform(post(DEACTIVATE_URL, device.getId()).with(ownerToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(DeviceStatus.INACTIVE.name()));

		assertThat(deviceRepository.findById(device.getId()).orElseThrow().getStatus())
				.isEqualTo(DeviceStatus.INACTIVE);
		AlertInstance closed = alertInstanceRepository.findById(alert.getId()).orElseThrow();
		assertThat(closed.getStatus()).isEqualTo(AlertStatus.CLOSED);
		assertThat(closed.getClosedAt()).isBetween(requestedAt, Instant.now());
	}

	@Test
	void deactivate_inactiveDevice_staysInactive() throws Exception {
		Device device = newDevice(currentUser);
		device.deactivate();
		deviceRepository.save(device);

		mockMvc.perform(post(DEACTIVATE_URL, device.getId()).with(ownerToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(DeviceStatus.INACTIVE.name()));
	}

	@Test
	void activate_inactiveDevice_returnsActive() throws Exception {
		Device device = newDevice(currentUser);
		device.deactivate();
		deviceRepository.save(device);

		mockMvc.perform(post(ACTIVATE_URL, device.getId()).with(ownerToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(DeviceStatus.ACTIVE.name()));

		assertThat(deviceRepository.findById(device.getId()).orElseThrow().getStatus())
				.isEqualTo(DeviceStatus.ACTIVE);
	}

	@ParameterizedTest(name = "{0} {1}")
	@MethodSource("idEndpoints")
	void idEndpoint_foreignDevice_returns404AndKeepsIt(HttpMethod method, String url) throws Exception {
		Device foreign = saveForeignDevice();

		mockMvc.perform(request(method, url, foreign.getId()).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomDeviceRequest())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail")
						.value(ErrorMessages.RESOURCE_NOT_FOUND.formatted(DEVICE_RESOURCE, foreign.getId())));

		Device stored = deviceRepository.findById(foreign.getId()).orElseThrow();
		assertThat(stored.getName()).isEqualTo(foreign.getName());
		assertThat(stored.getStatus()).isEqualTo(DeviceStatus.ACTIVE);
	}

	@Test
	void list_devicesOfSeveralUsers_returnsOnlyOwn() throws Exception {
		Device own = saveDevice();
		saveForeignDevice();

		String content = mockMvc.perform(get(DEVICES_URL).with(ownerToken()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		PageResponse<DeviceResponse> response = jsonMapper.readValue(content, new TypeReference<>() { });
		assertThat(response.content()).extracting(DeviceResponse::id).containsExactly(own.getId());
	}

	@Test
	void list_withoutToken_returns401() throws Exception {
		mockMvc.perform(get(DEVICES_URL))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.MISSING_OR_INVALID_TOKEN));
	}

	private Device saveDevice() {
		return saveDevice(currentUser);
	}

	private Device saveForeignDevice() {
		return saveDevice(saveManager());
	}

	private static DeviceRequest randomDeviceRequest() {
		return new DeviceRequest(FAKER.device().modelName(), FAKER.options().option(DeviceType.class),
				FAKER.address().fullAddress(),
				Map.of("serialNumber", FAKER.device().serial(), "vendor", FAKER.device().manufacturer()));
	}

	private static Stream<Arguments> invalidDeviceRequests() {
		String name = FAKER.device().modelName();
		DeviceType type = FAKER.options().option(DeviceType.class);
		String location = FAKER.address().fullAddress();
		String key = FAKER.lorem().word();
		String value = FAKER.lorem().word();
		String tooLongText = FAKER.lorem().characters(256);
		String tooLongLocation = FAKER.lorem().characters(1001);
		Map<String, String> tooManyAttributes = IntStream.rangeClosed(1, 51).boxed()
				.collect(Collectors.toMap(index -> key + index, _ -> value));
		return Stream.of(
				Arguments.of(new DeviceRequest(BLANK, type, location, null), NAME_FIELD),
				Arguments.of(new DeviceRequest(tooLongText, type, location, null), NAME_FIELD),
				Arguments.of(new DeviceRequest(name, null, location, null), TYPE_FIELD),
				Arguments.of(new DeviceRequest(name, type, BLANK, null), LOCATION_FIELD),
				Arguments.of(new DeviceRequest(name, type, tooLongLocation, null), LOCATION_FIELD),
				Arguments.of(new DeviceRequest(name, type, location, Map.of(BLANK, value)), ATTRIBUTES_FIELD),
				Arguments.of(new DeviceRequest(name, type, location, Map.of(tooLongText, value)), ATTRIBUTES_FIELD),
				Arguments.of(new DeviceRequest(name, type, location, Collections.singletonMap(key, null)),
						ATTRIBUTES_FIELD),
				Arguments.of(new DeviceRequest(name, type, location, Map.of(key, tooLongText)), ATTRIBUTES_FIELD),
				Arguments.of(new DeviceRequest(name, type, location, tooManyAttributes), ATTRIBUTES_FIELD));
	}

	private static Stream<Arguments> idEndpoints() {
		return Stream.of(
				Arguments.of(HttpMethod.GET, DEVICE_URL),
				Arguments.of(HttpMethod.PUT, DEVICE_URL),
				Arguments.of(HttpMethod.POST, ACTIVATE_URL),
				Arguments.of(HttpMethod.POST, DEACTIVATE_URL));
	}

	private static Stream<Arguments> nonPositiveIdRequests() {
		return Stream.of(0L, -1L).flatMap(id -> idEndpoints()
				.map(endpoint -> Arguments.of(endpoint.get()[0], endpoint.get()[1], id)));
	}

	private JwtRequestPostProcessor ownerToken() {
		return jwt().jwt(token -> token.subject(currentUser.getId().toString()));
	}

}
