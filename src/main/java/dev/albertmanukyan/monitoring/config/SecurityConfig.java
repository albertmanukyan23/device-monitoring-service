package dev.albertmanukyan.monitoring.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import dev.albertmanukyan.monitoring.config.properties.JwtProperties;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.service.DeviceService;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class SecurityConfig {

	public static final String DEVICE_KEY_HEADER = "X-Device-Key";

	private static final String HMAC_ALGORITHM = "HmacSHA256";
	private static final String METRICS_PATH = "/api/v1/metrics";

	@Bean
	@Order(1)
	SecurityFilterChain deviceFilterChain(HttpSecurity http, DeviceService deviceService, JsonMapper jsonMapper) {
		AuthenticationEntryPoint entryPoint = new ProblemDetailAuthenticationEntryPoint(
				new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), ErrorMessages.MISSING_OR_INVALID_DEVICE_KEY,
				jsonMapper);
		return http
				.securityMatcher(METRICS_PATH)
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.addFilterBefore(new DeviceKeyAuthenticationFilter(deviceService), AnonymousAuthenticationFilter.class)
				.authorizeHttpRequests(auth -> auth.anyRequest().hasRole(DeviceKeyAuthenticationFilter.DEVICE_ROLE))
				.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(entryPoint))
				.build();
	}

	@Bean
	@Order(2)
	SecurityFilterChain operatorFilterChain(HttpSecurity http, JsonMapper jsonMapper) {
		AuthenticationEntryPoint entryPoint = new ProblemDetailAuthenticationEntryPoint(
				new BearerTokenAuthenticationEntryPoint(), ErrorMessages.MISSING_OR_INVALID_TOKEN, jsonMapper);
		return http
				// stateless token API without cookies, so CSRF protection does not apply
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.POST, "/api/v1/users/register", "/api/v1/users/login").permitAll()
						.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
						.requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
						.anyRequest().authenticated())
				.oauth2ResourceServer(server -> server
						.jwt(Customizer.withDefaults())
						.authenticationEntryPoint(entryPoint))
				.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(entryPoint))
				.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	JwtEncoder jwtEncoder(JwtProperties properties) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(signingKey(properties)));
	}

	@Bean
	JwtDecoder jwtDecoder(JwtProperties properties) {
		return NimbusJwtDecoder.withSecretKey(signingKey(properties))
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
	}

	private static SecretKey signingKey(JwtProperties properties) {
		return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
	}

}
