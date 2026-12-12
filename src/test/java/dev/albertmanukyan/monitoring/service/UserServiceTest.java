package dev.albertmanukyan.monitoring.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.request.LoginRequest;
import dev.albertmanukyan.monitoring.dto.request.RegisterUserRequest;
import dev.albertmanukyan.monitoring.dto.response.TokenResponse;
import dev.albertmanukyan.monitoring.dto.response.UserResponse;
import dev.albertmanukyan.monitoring.exception.ConflictException;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.exception.UnauthorizedException;
import dev.albertmanukyan.monitoring.mapper.UserMapper;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.UserRepository;

import java.util.Locale;
import java.util.Optional;

import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

	private final Faker faker = new Faker();

	@Mock
	private UserRepository userRepository;

	@Mock
	private PasswordEncoder passwordEncoder;

	@Mock
	private TokenService tokenService;

	private UserService userService;

	@BeforeEach
	void createService() {
		userService = new UserService(userRepository, new UserMapper(), passwordEncoder, tokenService);
	}

	@Test
	void register_newEmail_savesLowercasedEmailAndEncodedPassword() {
		String email = randomEmail();
		String password = randomPassword();
		String passwordHash = faker.hashing().sha256();
		RegisterUserRequest request = new RegisterUserRequest(faker.name().firstName(), faker.name().lastName(),
				email.toUpperCase(Locale.ROOT), password);
		when(userRepository.existsByEmail(email)).thenReturn(false);
		when(passwordEncoder.encode(password)).thenReturn(passwordHash);
		when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

		UserResponse response = userService.register(request);

		ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
		verify(userRepository).save(saved.capture());
		assertThat(saved.getValue().getEmail()).isEqualTo(email);
		assertThat(saved.getValue().getPasswordHash()).isEqualTo(passwordHash);
		assertThat(response.email()).isEqualTo(email);
	}

	@Test
	void register_existingEmail_throwsConflictAndDoesNotSave() {
		String email = randomEmail();
		RegisterUserRequest request = new RegisterUserRequest(faker.name().firstName(), faker.name().lastName(),
				email, randomPassword());
		when(userRepository.existsByEmail(email)).thenReturn(true);

		assertThatThrownBy(() -> userService.register(request))
				.isInstanceOf(ConflictException.class)
				.hasMessage(ErrorMessages.USER_EMAIL_ALREADY_EXISTS.formatted(email));

		verify(userRepository, never()).save(any());
	}

	@Test
	void login_validCredentials_returnsIssuedToken() {
		String email = randomEmail();
		String password = randomPassword();
		String passwordHash = faker.hashing().sha256();
		User user = newUser(email, passwordHash);
		TokenResponse token = new TokenResponse(faker.hashing().sha256(), "Bearer", 3600);
		when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
		when(passwordEncoder.matches(password, passwordHash)).thenReturn(true);
		when(tokenService.issue(user)).thenReturn(token);

		TokenResponse response = userService.login(new LoginRequest(email.toUpperCase(Locale.ROOT), password));

		assertThat(response).isSameAs(token);
	}

	@Test
	void login_unknownEmail_throwsInvalidCredentials() {
		String email = randomEmail();
		LoginRequest request = new LoginRequest(email, randomPassword());
		when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> userService.login(request))
				.isInstanceOf(UnauthorizedException.class)
				.hasMessage(ErrorMessages.INVALID_CREDENTIALS);

		verify(tokenService, never()).issue(any());
	}

	@Test
	void login_wrongPassword_throwsInvalidCredentials() {
		String email = randomEmail();
		String wrongPassword = randomPassword();
		String passwordHash = faker.hashing().sha256();
		User user = newUser(email, passwordHash);
		when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
		when(passwordEncoder.matches(wrongPassword, passwordHash)).thenReturn(false);

		assertThatThrownBy(() -> userService.login(new LoginRequest(email, wrongPassword)))
				.isInstanceOf(UnauthorizedException.class)
				.hasMessage(ErrorMessages.INVALID_CREDENTIALS);

		verify(tokenService, never()).issue(any());
	}

	@Test
	void findUser_existingUser_returnsIt() {
		long id = faker.number().positive();
		User user = newUser(randomEmail(), faker.hashing().sha256());
		when(userRepository.findById(id)).thenReturn(Optional.of(user));

		User found = userService.findUser(id);

		assertThat(found).isSameAs(user);
	}

	@Test
	void findUser_unknownUser_throwsUnauthorized() {
		long id = faker.number().positive();
		when(userRepository.findById(id)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> userService.findUser(id))
				.isInstanceOf(UnauthorizedException.class)
				.hasMessage(ErrorMessages.INVALID_TOKEN_SUBJECT);
	}

	private User newUser(String email, String passwordHash) {
		return new User(faker.name().firstName(), faker.name().lastName(), email, passwordHash);
	}

	private String randomEmail() {
		return faker.internet().emailAddress().toLowerCase(Locale.ROOT);
	}

	// stays inside the 8..72 characters accepted by the API
	private String randomPassword() {
		return faker.credentials().password(8, 20);
	}

}
