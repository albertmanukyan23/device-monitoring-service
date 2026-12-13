package dev.albertmanukyan.monitoring.dto.request;

import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public record MetricRequest(
		@NotBlank @Size(max = 255)
		@Pattern(regexp = NAME_PATTERN, message = ErrorMessages.METRIC_NAME_FORMAT)
		String name,
		@NotNull BigDecimal value,
		@NotNull @PastOrPresent Instant measuredAt) {

	// lower snake_case, so a rule's metric name matches what devices send
	public static final String NAME_PATTERN = "^[a-z][a-z0-9_]*$";

}
