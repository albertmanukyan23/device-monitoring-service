package dev.albertmanukyan.monitoring.dto.notification;

import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import java.util.List;

// one message to one recipient over one channel, listing every alert collected for them in one dispatcher run;
// outboxIds are the events it covers, marked sent or failed together
public record NotificationMessage(
		Long recipientId,
		String recipientAddress,
		NotificationChannel channel,
		List<String> alertSummaries,
		List<Long> outboxIds) {
}
