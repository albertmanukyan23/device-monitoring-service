package dev.albertmanukyan.monitoring.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import dev.albertmanukyan.monitoring.config.properties.JwtProperties;
import dev.albertmanukyan.monitoring.dto.response.TokenResponse;
import dev.albertmanukyan.monitoring.model.User;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class TokenServiceTest {

	private static final String SECRET = "test-only-secret-key-of-at-least-32-bytes";
	private static final SecretKey KEY = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);

	private final JwtDecoder jwtDecoder = NimbusJwtDecoder.withSecretKey(KEY).macAlgorithm(MacAlgorithm.HS256).build();
	private final TokenService tokenService = new TokenService(
			new NimbusJwtEncoder(new ImmutableSecret<>(KEY)),
			new JwtProperties(SECRET, Duration.ofHours(1)),
			Clock.fixed(NOW, ZoneOffset.UTC));

	@Test
	void issue_user_returnsSignedTokenWithSubjectAndExpiry() {
		User user = mock(User.class);
		when(user.getId()).thenReturn(42L);

		TokenResponse response = tokenService.issue(user);

		assertThat(response.tokenType()).isEqualTo("Bearer");
		assertThat(response.expiresIn()).isEqualTo(3600);
		Jwt jwt = jwtDecoder.decode(response.accessToken());
		assertThat(jwt.getSubject()).isEqualTo("42");
		assertThat(jwt.getIssuedAt()).isEqualTo(NOW);
		assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(1)));
	}

}
