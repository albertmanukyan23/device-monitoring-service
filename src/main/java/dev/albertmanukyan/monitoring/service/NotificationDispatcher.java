package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.dto.notification.NotificationMessage;
import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

// not transactional: claiming and marking are separate transactions, sending happens between them
@Slf4j
@Service
class NotificationDispatcher {

	private static final String CHANNEL_NOT_SUPPORTED = "Channel %s is not supported yet";

	private final NotificationService notificationService;
	private final Map<NotificationChannel, NotificationSender> senders = new EnumMap<>(NotificationChannel.class);

	NotificationDispatcher(NotificationService notificationService, List<NotificationSender> senders) {
		this.notificationService = notificationService;
		senders.forEach(sender -> this.senders.put(sender.channel(), sender));
	}

	@Scheduled(
			initialDelayString = "${notifications.poll-interval}",
			fixedDelayString = "${notifications.poll-interval}")
	void dispatch() {
		notificationService.claimMessages().forEach(this::deliver);
	}

	private void deliver(NotificationMessage message) {
		NotificationSender sender = senders.get(message.channel());
		if (sender == null) {
			String reason = CHANNEL_NOT_SUPPORTED.formatted(message.channel());
			log.warn("{}, {} event(s) marked failed", reason, message.outboxIds().size());
			notificationService.markUnsupported(message.outboxIds(), reason);
			return;
		}
		try {
			sender.send(message);
			notificationService.markSent(message.outboxIds());
			log.info("Message with {} alert(s) for user {} handled by {} channel", message.outboxIds().size(),
					message.recipientId(), message.channel());
		} catch (RuntimeException exception) {
			log.warn("Message for user {} via {} failed: {}", message.recipientId(), message.channel(),
					exception.getClass().getSimpleName());
			notificationService.markFailed(message.outboxIds(), exception.getMessage());
		}
	}

}
