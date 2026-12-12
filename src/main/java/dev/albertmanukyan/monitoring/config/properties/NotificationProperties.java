package dev.albertmanukyan.monitoring.config.properties;

import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import dev.albertmanukyan.monitoring.enums.Severity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("notifications")
public record NotificationProperties(
		@NotNull NotificationChannel channel,
		@NotNull Severity minSeverity,
		@Positive int batchSize,
		@NotNull Duration lease,
		@Positive int maxAttempts,
		@NotNull Duration retryDelay,
		@NotBlank String fromAddress) {
}
