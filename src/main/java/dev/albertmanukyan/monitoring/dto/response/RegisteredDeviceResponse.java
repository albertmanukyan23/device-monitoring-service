package dev.albertmanukyan.monitoring.dto.response;

import dev.albertmanukyan.monitoring.enums.DeviceStatus;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;

public record RegisteredDeviceResponse(
		Long id,
		String name,
		DeviceType type,
		String location,
		Map<String, String> attributes,
		DeviceStatus status,
		ManagerResponse manager,
		Instant createdAt,
		@Schema(description = "Device key for the X-Device-Key header; shown only once")
		String apiKey) {
}
