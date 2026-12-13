package dev.albertmanukyan.monitoring.config;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import tools.jackson.databind.json.JsonMapper;

@RequiredArgsConstructor
class ProblemDetailAuthenticationEntryPoint implements AuthenticationEntryPoint {

	private final AuthenticationEntryPoint delegate;
	private final String detail;
	private final JsonMapper jsonMapper;

	@Override
	public void commence(
			@NonNull HttpServletRequest request,
			@NonNull HttpServletResponse response,
			@NonNull AuthenticationException exception
	) throws IOException, ServletException {

		delegate.commence(request, response, exception);
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		jsonMapper.writeValue(response.getOutputStream(),
				ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, detail));
	}

}
