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

import dev.albertmanukyan.monitoring.config.TestcontainersConfiguration;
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
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DeviceControllerTest {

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
	void create_validRequest_returns201ActiveDevice() throws Exception {
		DeviceRequest request = randomDeviceRequest();
		User manager = saveManager();

		String content = mockMvc.perform(post(DEVICES_URL).with(tokenOf(manager))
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
		assertThat(response.manager()).isEqualTo(new ManagerResponse(manager.getId(), manager.getName(),
				manager.getSurname(), manager.getEmail()));
		assertThat(deviceRepository.existsById(response.id())).isTrue();
		assertThat(response.apiKey()).startsWith(DeviceKeyService.KEY_PREFIX);
		assertThat(deviceRepository.findById(response.id()).orElseThrow().getApiKeyHash())
				.isEqualTo(deviceKeyService.hash(response.apiKey()));
	}

	@Test
	void create_withoutAttributes_returnsEmptyAttributes() throws Exception {
		DeviceRequest request = new DeviceRequest(FAKER.device().modelName(), FAKER.options().option(DeviceType.class),
				FAKER.address().fullAddress(), null);

		String content = mockMvc.perform(post(DEVICES_URL).with(tokenOf(saveManager()))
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

	@Test
	void get_unknownId_returns404() throws Exception {
		long id = unknownId();

		mockMvc.perform(get(DEVICE_URL, id).with(ownerToken()))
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
		assertThat(deviceRepository.findById(device.getId()).orElseThrow().getName()).isEqualTo(request.name());
	}

	@Test
	void update_unknownId_returns404() throws Exception {
		long id = unknownId();

		mockMvc.perform(put(DEVICE_URL, id).with(ownerToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(randomDeviceRequest())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.RESOURCE_NOT_FOUND.formatted(DEVICE_RESOURCE, id)));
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
	void deactivate_activeDevice_returnsInactive() throws Exception {
		Device device = saveDevice();

		mockMvc.perform(post(DEACTIVATE_URL, device.getId()).with(ownerToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(DeviceStatus.INACTIVE.name()));

		assertThat(deviceRepository.findById(device.getId()).orElseThrow().getStatus())
				.isEqualTo(DeviceStatus.INACTIVE);
	}

	@Test
	void deactivate_deviceWithOpenAlert_closesIt() throws Exception {
		Device device = saveDevice();
		AlertRule rule = alertRuleRepository.save(new AlertRule(device, FAKER.lorem().word().toLowerCase(Locale.ROOT),
				RuleOperator.GREATER_THAN, BigDecimal.TEN, Severity.HIGH));
		AlertInstance alert = alertInstanceRepository.save(new AlertInstance(rule, BigDecimal.valueOf(20),
				Instant.now().minus(1, ChronoUnit.HOURS)));

		mockMvc.perform(post(DEACTIVATE_URL, device.getId()).with(ownerToken()))
				.andExpect(status().isOk());

		AlertInstance closed = alertInstanceRepository.findById(alert.getId()).orElseThrow();
		assertThat(closed.getStatus()).isEqualTo(AlertStatus.CLOSED);
		assertThat(closed.getClosedAt()).isNotNull();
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

	@ParameterizedTest
	@ValueSource(strings = {ACTIVATE_URL, DEACTIVATE_URL})
	void lifecycleAction_unknownId_returns404(String url) throws Exception {
		long id = unknownId();

		mockMvc.perform(post(url, id).with(ownerToken()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.RESOURCE_NOT_FOUND.formatted(DEVICE_RESOURCE, id)));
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
		return deviceRepository.save(newDevice(currentUser));
	}

	private Device saveForeignDevice() {
		return deviceRepository.save(newDevice(saveManager()));
	}

	private Device newDevice(User manager) {
		DeviceRequest request = randomDeviceRequest();
		Device device = new Device(request.name(), request.type(), request.location(), request.attributes(),
				manager);
		device.issueApiKey(FAKER.hashing().sha256());
		return device;
	}

	private static DeviceRequest randomDeviceRequest() {
		return new DeviceRequest(FAKER.device().modelName(), FAKER.options().option(DeviceType.class),
				FAKER.address().fullAddress(),
				Map.of("serialNumber", FAKER.device().serial(), "vendor", FAKER.device().manufacturer()));
	}

	private static long unknownId() {
		return FAKER.number().numberBetween(1_000_000L, 2_000_000L);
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
				.collect(Collectors.toMap(index -> key + index, index -> value));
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
		return tokenOf(currentUser);
	}

	private static JwtRequestPostProcessor tokenOf(User user) {
		return jwt().jwt(token -> token.subject(user.getId().toString()));
	}

	private User saveManager() {
		return userRepository.save(new User(FAKER.name().firstName(), FAKER.name().lastName(),
				FAKER.internet().emailAddress().toLowerCase(Locale.ROOT), FAKER.hashing().sha256()));
	}

}
