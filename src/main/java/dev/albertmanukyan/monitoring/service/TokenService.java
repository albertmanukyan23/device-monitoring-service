package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.config.properties.JwtProperties;
import dev.albertmanukyan.monitoring.dto.response.TokenResponse;
import dev.albertmanukyan.monitoring.model.User;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TokenService {

	private static final String TOKEN_TYPE = "Bearer";

	private final JwtEncoder jwtEncoder;
	private final JwtProperties jwtProperties;
	private final Clock clock;

	public TokenResponse issue(User user) {
		Instant issuedAt = Instant.now(clock);
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.subject(user.getId().toString())
				.issuedAt(issuedAt)
				.expiresAt(issuedAt.plus(jwtProperties.expiration()))
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new TokenResponse(token, TOKEN_TYPE, jwtProperties.expiration().toSeconds());
	}

}
