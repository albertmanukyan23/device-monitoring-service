package dev.albertmanukyan.monitoring.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.albertmanukyan.monitoring.config.TestcontainersConfiguration;
import dev.albertmanukyan.monitoring.dto.request.LoginRequest;
import dev.albertmanukyan.monitoring.dto.request.RegisterUserRequest;
import dev.albertmanukyan.monitoring.dto.response.TokenResponse;
import dev.albertmanukyan.monitoring.dto.response.UserResponse;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.AlertInstanceRepository;
import dev.albertmanukyan.monitoring.repository.AlertRuleRepository;
import dev.albertmanukyan.monitoring.repository.DeviceRepository;
import dev.albertmanukyan.monitoring.repository.MetricRepository;
import dev.albertmanukyan.monitoring.repository.NotificationOutboxRepository;
import dev.albertmanukyan.monitoring.repository.UserRepository;
import java.util.Locale;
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
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class UserControllerTest {

	private static final String REGISTER_URL = "/api/v1/users/register";
	private static final String LOGIN_URL = "/api/v1/users/login";
	private static final String DEVICES_URL = "/api/v1/devices";
	private static final String BEARER_PREFIX = "Bearer ";
	private static final String NAME_FIELD = "name";
	private static final String SURNAME_FIELD = "surname";
	private static final String EMAIL_FIELD = "email";
	private static final String PASSWORD_FIELD = "password";
	private static final String BLANK = " ";
	private static final Faker FAKER = new Faker();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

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

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JwtDecoder jwtDecoder;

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
	void register_validRequest_returns201WithLowercasedEmail() throws Exception {
		String email = randomEmail();
		String password = randomPassword();
		RegisterUserRequest request = new RegisterUserRequest(FAKER.name().firstName(), FAKER.name().lastName(),
				email.toUpperCase(Locale.ROOT), password);

		String content = mockMvc.perform(post(REGISTER_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist())
				.andReturn().getResponse().getContentAsString();

		UserResponse response = jsonMapper.readValue(content, UserResponse.class);
		assertThat(response.id()).isNotNull();
		assertThat(response.name()).isEqualTo(request.name());
		assertThat(response.surname()).isEqualTo(request.surname());
		assertThat(response.email()).isEqualTo(email);
		assertThat(response.createdAt()).isNotNull();
		User saved = userRepository.findByEmail(email).orElseThrow();
		assertThat(saved.getPasswordHash()).isNotEqualTo(password);
		assertThat(passwordEncoder.matches(password, saved.getPasswordHash())).isTrue();
	}

	@Test
	void register_emailTakenInOtherCase_returns409() throws Exception {
		String email = randomEmail();
		userRepository.save(new User(FAKER.name().firstName(), FAKER.name().lastName(), email,
				passwordEncoder.encode(randomPassword())));
		RegisterUserRequest request = new RegisterUserRequest(FAKER.name().firstName(), FAKER.name().lastName(),
				email.toUpperCase(Locale.ROOT), randomPassword());

		mockMvc.perform(post(REGISTER_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.USER_EMAIL_ALREADY_EXISTS.formatted(email)));

		assertThat(userRepository.count()).isEqualTo(1);
	}

	@ParameterizedTest(name = "{1}")
	@MethodSource("invalidRegisterRequests")
	void register_invalidBody_returns400(RegisterUserRequest request, String invalidField) throws Exception {
		mockMvc.perform(post(REGISTER_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.VALIDATION_FAILED))
				.andExpect(jsonPath("$.errors." + invalidField).exists());

		assertThat(userRepository.count()).isZero();
	}

	@Test
	void register_malformedJson_returns400() throws Exception {
		mockMvc.perform(post(REGISTER_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":"))
				.andExpect(status().isBadRequest());

		assertThat(userRepository.count()).isZero();
	}

	@Test
	void login_validCredentials_returnsToken() throws Exception {
		String email = randomEmail();
		String password = randomPassword();
		User user = userRepository.save(new User(FAKER.name().firstName(), FAKER.name().lastName(), email,
				passwordEncoder.encode(password)));
		LoginRequest request = new LoginRequest(email.toUpperCase(Locale.ROOT), password);

		String content = mockMvc.perform(post(LOGIN_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		TokenResponse response = jsonMapper.readValue(content, TokenResponse.class);
		assertThat(response.tokenType()).isEqualTo("Bearer");
		assertThat(response.expiresIn()).isEqualTo(3600);
		assertThat(jwtDecoder.decode(response.accessToken()).getSubject()).isEqualTo(user.getId().toString());
	}

	@Test
	void login_wrongPassword_returns401() throws Exception {
		String email = randomEmail();
		userRepository.save(new User(FAKER.name().firstName(), FAKER.name().lastName(), email,
				passwordEncoder.encode(randomPassword())));
		LoginRequest request = new LoginRequest(email, randomPassword());

		mockMvc.perform(post(LOGIN_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.INVALID_CREDENTIALS));
	}

	@Test
	void login_unknownEmail_returns401() throws Exception {
		LoginRequest request = new LoginRequest(randomEmail(), randomPassword());

		mockMvc.perform(post(LOGIN_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value(ErrorMessages.INVALID_CREDENTIALS));
	}

	@ParameterizedTest(name = "{1}")
	@MethodSource("invalidLoginRequests")
	void login_invalidBody_returns400(LoginRequest request, String invalidField) throws Exception {
		mockMvc.perform(post(LOGIN_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(request)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors." + invalidField).exists());
	}

	@Test
	void protectedEndpoint_withoutToken_returns401() throws Exception {
		mockMvc.perform(get(DEVICES_URL))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value(ErrorMessages.MISSING_OR_INVALID_TOKEN));
	}

	@Test
	void protectedEndpoint_invalidToken_returns401() throws Exception {
		mockMvc.perform(get(DEVICES_URL).header(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + FAKER.lorem().word()))
				.andExpect(status().isUnauthorized())
				.andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE))
				.andExpect(jsonPath("$.detail").value(ErrorMessages.MISSING_OR_INVALID_TOKEN));
	}

	private static Stream<Arguments> invalidRegisterRequests() {
		String name = FAKER.name().firstName();
		String surname = FAKER.name().lastName();
		String email = randomEmail();
		String password = randomPassword();
		String tooLongText = FAKER.lorem().characters(256);
		String malformedEmail = FAKER.lorem().word();
		String tooLongEmail = FAKER.lorem().characters(250) + "@" + FAKER.internet().domainName();
		String tooShortPassword = FAKER.lorem().characters(7);
		String tooLongPassword = FAKER.lorem().characters(73);
		return Stream.of(
				Arguments.of(new RegisterUserRequest(BLANK, surname, email, password), NAME_FIELD),
				Arguments.of(new RegisterUserRequest(tooLongText, surname, email, password), NAME_FIELD),
				Arguments.of(new RegisterUserRequest(name, BLANK, email, password), SURNAME_FIELD),
				Arguments.of(new RegisterUserRequest(name, null, email, password), SURNAME_FIELD),
				Arguments.of(new RegisterUserRequest(name, tooLongText, email, password), SURNAME_FIELD),
				Arguments.of(new RegisterUserRequest(name, surname, BLANK, password), EMAIL_FIELD),
				Arguments.of(new RegisterUserRequest(name, surname, malformedEmail, password), EMAIL_FIELD),
				Arguments.of(new RegisterUserRequest(name, surname, tooLongEmail, password), EMAIL_FIELD),
				Arguments.of(new RegisterUserRequest(name, surname, email, BLANK), PASSWORD_FIELD),
				Arguments.of(new RegisterUserRequest(name, surname, email, tooShortPassword), PASSWORD_FIELD),
				Arguments.of(new RegisterUserRequest(name, surname, email, tooLongPassword), PASSWORD_FIELD));
	}

	private static Stream<Arguments> invalidLoginRequests() {
		String email = randomEmail();
		String password = randomPassword();
		String tooLongEmail = FAKER.lorem().characters(256);
		String tooLongPassword = FAKER.lorem().characters(73);
		return Stream.of(
				Arguments.of(new LoginRequest(BLANK, password), EMAIL_FIELD),
				Arguments.of(new LoginRequest(email, BLANK), PASSWORD_FIELD),
				Arguments.of(new LoginRequest(tooLongEmail, password), EMAIL_FIELD),
				Arguments.of(new LoginRequest(email, tooLongPassword), PASSWORD_FIELD));
	}

	private static String randomEmail() {
		return FAKER.internet().emailAddress().toLowerCase(Locale.ROOT);
	}

	private static String randomPassword() {
		return FAKER.credentials().password(8, 20);
	}

}
