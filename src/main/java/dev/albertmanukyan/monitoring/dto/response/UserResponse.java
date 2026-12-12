package dev.albertmanukyan.monitoring.dto.response;

import java.time.Instant;

public record UserResponse(
		Long id,
		String name,
		String surname,
		String email,
		Instant createdAt) {
}
