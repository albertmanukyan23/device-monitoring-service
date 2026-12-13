package dev.albertmanukyan.monitoring.dto.notification;

import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import java.util.List;

public record NotificationMessage(
		Long recipientId,
		String recipientAddress,
		NotificationChannel channel,
		List<String> alertSummaries,
		List<Long> outboxIds) {
}
