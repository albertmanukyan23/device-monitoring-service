package dev.albertmanukyan.monitoring.dto.response;

import dev.albertmanukyan.monitoring.enums.DeviceStatus;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import java.time.Instant;
import java.util.Map;

public record DeviceResponse(
		Long id,
		String name,
		DeviceType type,
		String location,
		Map<String, String> attributes,
		DeviceStatus status,
		ManagerResponse manager,
		Instant createdAt) {
}
