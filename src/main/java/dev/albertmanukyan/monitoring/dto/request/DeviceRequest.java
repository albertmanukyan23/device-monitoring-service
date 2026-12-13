package dev.albertmanukyan.monitoring.dto.request;

import dev.albertmanukyan.monitoring.enums.DeviceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record DeviceRequest(
		@NotBlank @Size(max = 255) String name,
		@NotNull DeviceType type,
		@NotBlank @Size(max = 1000) String location,
		@Size(max = 50)
		Map<@NotBlank @Size(max = 255) String, @NotNull @Size(max = 255) String> attributes) {
}
