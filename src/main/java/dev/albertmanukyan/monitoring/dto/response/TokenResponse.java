package dev.albertmanukyan.monitoring.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record TokenResponse(
		String accessToken,
		String tokenType,
		@Schema(description = "Token lifetime in seconds", example = "3600") long expiresIn) {
}
