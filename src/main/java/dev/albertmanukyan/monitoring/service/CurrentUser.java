package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.exception.UnauthorizedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class CurrentUser {

	public Long id() {
		if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token)) {
			throw new IllegalStateException("No operator JWT in the security context");
		}
		String subject = token.getToken().getSubject();
		try {
			return Long.valueOf(subject == null ? "" : subject);
		} catch (NumberFormatException _) {
			log.warn("Token subject is not a user id");
			throw new UnauthorizedException(ErrorMessages.INVALID_TOKEN_SUBJECT);
		}
	}

}
