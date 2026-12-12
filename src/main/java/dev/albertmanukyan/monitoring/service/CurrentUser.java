package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.exception.UnauthorizedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

// the operator of the current request; the token is signed by us and its subject is the user id
@Slf4j
@Component
public class CurrentUser {

	public Long id() {
		JwtAuthenticationToken token = (JwtAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();
		try {
			return Long.valueOf(token.getToken().getSubject());
		} catch (NumberFormatException _) {
			log.warn("Token subject is not a user id");
			throw new UnauthorizedException(ErrorMessages.INVALID_TOKEN_SUBJECT);
		}
	}

}
