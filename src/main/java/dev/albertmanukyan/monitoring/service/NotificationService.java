package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.dto.notification.NotificationMessage;
import dev.albertmanukyan.monitoring.config.properties.NotificationProperties;
import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.NotificationOutbox;
import dev.albertmanukyan.monitoring.repository.NotificationOutboxRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

	private static final String SUMMARY_FORMAT = "%s: %s = %s on %s (%s), opened at %s";

	private final NotificationOutboxRepository notificationOutboxRepository;
	private final NotificationProperties properties;
	private final Clock clock;

	// runs inside the metric transaction: an alert is never stored without its notification
	@Transactional(propagation = Propagation.MANDATORY)
	public void enqueue(List<AlertInstance> alerts) {
		Instant now = Instant.now(clock);
		List<NotificationOutbox> events = alerts.stream()
				.filter(alert -> alert.getSeverity().isAtLeast(properties.minSeverity()))
				.map(alert -> new NotificationOutbox(alert, alert.getDevice().getManager(), properties.channel(),
						summaryOf(alert), now))
				.toList();
		if (!events.isEmpty()) {
			notificationOutboxRepository.saveAll(events);
			log.debug("Queued {} notification(s)", events.size());
		}
	}

	// claims due events under a lease and groups them, so each recipient gets one message per channel and run
	@Transactional
	List<NotificationMessage> claimMessages() {
		Instant now = Instant.now(clock);
		List<NotificationOutbox> events = notificationOutboxRepository.findDueForUpdate(now, properties.batchSize());
		events.forEach(event -> event.claim(now.plus(properties.lease())));
		Map<RecipientChannel, List<NotificationOutbox>> groups = events.stream().collect(Collectors.groupingBy(
				event -> new RecipientChannel(event.getRecipient().getId(), event.getChannel()),
				LinkedHashMap::new, Collectors.toList()));
		if (!events.isEmpty()) {
			log.debug("Claimed {} event(s) in {} message(s)", events.size(), groups.size());
		}
		return groups.entrySet().stream()
				.map(group -> toMessage(group.getKey(), group.getValue()))
				.toList();
	}

	@Transactional
	void markSent(List<Long> outboxIds) {
		Instant now = Instant.now(clock);
		notificationOutboxRepository.findAllById(outboxIds).forEach(event -> event.markSent(now));
	}

	@Transactional
	void markFailed(List<Long> outboxIds, String error) {
		Instant now = Instant.now(clock);
		for (NotificationOutbox event : notificationOutboxRepository.findAllById(outboxIds)) {
			if (event.getAttempts() + 1 >= properties.maxAttempts()) {
				event.markFailed(error);
				log.error("Notification {} for alert {} given up after {} attempts", event.getId(),
						event.getAlert().getId(), event.getAttempts());
			} else {
				Instant retryAt = now.plus(properties.retryDelay().multipliedBy(1L << event.getAttempts()));
				event.scheduleRetry(retryAt, error);
				log.warn("Notification {} retry {} scheduled at {}", event.getId(), event.getAttempts(), retryAt);
			}
		}
	}

	// retrying cannot help a channel that has no sender, so the events fail at once
	@Transactional
	void markUnsupported(List<Long> outboxIds, String reason) {
		notificationOutboxRepository.findAllById(outboxIds).forEach(event -> event.markFailed(reason));
	}

	private static NotificationMessage toMessage(RecipientChannel key, List<NotificationOutbox> events) {
		return new NotificationMessage(key.recipientId(), events.getFirst().getRecipientAddress(), key.channel(),
				events.stream().map(NotificationOutbox::getSummary).toList(),
				events.stream().map(NotificationOutbox::getId).toList());
	}

	private static String summaryOf(AlertInstance alert) {
		return SUMMARY_FORMAT.formatted(alert.getSeverity(), alert.getMetricName(),
				alert.getTriggerValue().toPlainString(), alert.getDevice().getName(), alert.getDevice().getLocation(),
				alert.getOpenedAt());
	}

	private record RecipientChannel(Long recipientId, NotificationChannel channel) {
	}

}
