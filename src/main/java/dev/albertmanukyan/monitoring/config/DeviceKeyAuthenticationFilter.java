package dev.albertmanukyan.monitoring.config;

import dev.albertmanukyan.monitoring.service.DeviceService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

// not a Spring bean on purpose: Boot would otherwise register it for every request, not only the device chain
@Slf4j
@RequiredArgsConstructor
class DeviceKeyAuthenticationFilter extends OncePerRequestFilter {

	static final String DEVICE_ROLE = "DEVICE";

	private static final List<SimpleGrantedAuthority> DEVICE_AUTHORITIES =
			List.of(new SimpleGrantedAuthority("ROLE_" + DEVICE_ROLE));

	private final DeviceService deviceService;

	@Override
	protected void doFilterInternal(
			@NonNull HttpServletRequest request,
			@NonNull HttpServletResponse response,
			@NonNull FilterChain filterChain) throws ServletException, IOException {

		String apiKey = request.getHeader(SecurityConfig.DEVICE_KEY_HEADER);
		if (apiKey != null) {
			deviceService.findIdByApiKey(apiKey).ifPresentOrElse(deviceId -> SecurityContextHolder.getContext()
					.setAuthentication(new PreAuthenticatedAuthenticationToken(deviceId, null, DEVICE_AUTHORITIES)),
					() -> log.warn("Rejected metric request with an unknown device key"));
		}
		filterChain.doFilter(request, response);
	}

}
