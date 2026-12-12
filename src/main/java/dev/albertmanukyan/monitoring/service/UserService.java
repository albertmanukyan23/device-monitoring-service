package dev.albertmanukyan.monitoring.service;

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

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

	private final UserRepository userRepository;
	private final UserMapper userMapper;
	private final PasswordEncoder passwordEncoder;
	private final TokenService tokenService;

	@Transactional
	public UserResponse register(RegisterUserRequest request) {
		String email = normalizeEmail(request.email());
		if (userRepository.existsByEmail(email)) {
			throw new ConflictException(ErrorMessages.USER_EMAIL_ALREADY_EXISTS.formatted(email));
		}
		User user = userMapper.toEntity(request, email, passwordEncoder.encode(request.password()));
		User saved = userRepository.save(user);
		log.info("User {} registered", saved.getId());
		return userMapper.toResponse(saved);
	}

	// unknown email and wrong password fail identically so the API does not reveal registered emails
	@Transactional(readOnly = true)
	public TokenResponse login(LoginRequest request) {
		User user = userRepository.findByEmail(normalizeEmail(request.email()))
				.filter(found -> passwordEncoder.matches(request.password(), found.getPasswordHash()))
				.orElseThrow(UserService::invalidCredentials);
		log.info("User {} logged in", user.getId());
		return tokenService.issue(user);
	}

	// the id comes from a token we signed, so an unknown one means the user no longer exists
	@Transactional(readOnly = true)
	public User findUser(Long id) {
		return userRepository.findById(id).orElseThrow(UserService::invalidSubject);
	}

	private static UnauthorizedException invalidCredentials() {
		log.warn("Failed login attempt");
		return new UnauthorizedException(ErrorMessages.INVALID_CREDENTIALS);
	}

	private static UnauthorizedException invalidSubject() {
		log.warn("Token subject does not match a user");
		return new UnauthorizedException(ErrorMessages.INVALID_TOKEN_SUBJECT);
	}

	private static String normalizeEmail(String email) {
		return email.toLowerCase(Locale.ROOT);
	}

}
