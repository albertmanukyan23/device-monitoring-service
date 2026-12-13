package dev.albertmanukyan.monitoring.model;

import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import dev.albertmanukyan.monitoring.enums.NotificationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;

@Entity
@Getter
@Table(name = "notification_outbox")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationOutbox {

	private static final int MAX_ERROR_LENGTH = 1000;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@JoinColumn(name = "alert_id")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private AlertInstance alert;

	@JoinColumn(name = "recipient_id")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private User recipient;

	private String recipientAddress;

	@Enumerated(EnumType.STRING)
	private NotificationChannel channel;

	private String summary;

	@Enumerated(EnumType.STRING)
	private NotificationStatus status;

	private int attempts;

	private Instant nextAttemptAt;

	private Instant lockedUntil;

	private String lastError;

	private Instant sentAt;

	@Generated
	@Column(insertable = false, updatable = false)
	private Instant createdAt;

	public NotificationOutbox(AlertInstance alert, User recipient, NotificationChannel channel, String summary,
			Instant nextAttemptAt) {
		this.alert = alert;
		this.recipient = recipient;
		this.recipientAddress = recipient.getEmail();
		this.channel = channel;
		this.summary = summary;
		this.status = NotificationStatus.PENDING;
		this.nextAttemptAt = nextAttemptAt;
	}

	public void claim(Instant lockedUntil) {
		this.status = NotificationStatus.PROCESSING;
		this.lockedUntil = lockedUntil;
	}

	public void markSent(Instant sentAt) {
		this.status = NotificationStatus.SENT;
		this.sentAt = sentAt;
		this.lockedUntil = null;
	}

	public void scheduleRetry(Instant nextAttemptAt, String error) {
		this.attempts++;
		this.status = NotificationStatus.PENDING;
		this.nextAttemptAt = nextAttemptAt;
		this.lockedUntil = null;
		this.lastError = truncate(error);
	}

	public void markFailed(String error) {
		this.attempts++;
		this.status = NotificationStatus.FAILED;
		this.lockedUntil = null;
		this.lastError = truncate(error);
	}

	private static String truncate(String error) {
		if (error == null || error.length() <= MAX_ERROR_LENGTH) {
			return error;
		}
		return error.substring(0, MAX_ERROR_LENGTH);
	}

}
