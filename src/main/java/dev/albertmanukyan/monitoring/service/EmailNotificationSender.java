package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.dto.notification.NotificationMessage;
import dev.albertmanukyan.monitoring.config.properties.NotificationProperties;
import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
class EmailNotificationSender implements NotificationSender {

	private static final String SUBJECT_FORMAT = "%d new device alert(s)";
	private static final String BODY_HEADER = "New alerts on devices you manage:";
	private static final String LINE_PREFIX = System.lineSeparator() + "- ";

	// Spring Boot creates a JavaMailSender only when SPRING_MAIL_HOST is set
	private final ObjectProvider<JavaMailSender> mailSender;
	private final NotificationProperties properties;

	@Override
	public NotificationChannel channel() {
		return NotificationChannel.EMAIL;
	}

	@Override
	public void send(NotificationMessage message) {
		JavaMailSender sender = mailSender.getIfAvailable();
		if (sender == null) {
			log.info("SMTP not configured, email for user {} not sent", message.recipientId());
			return;
		}
		SimpleMailMessage email = new SimpleMailMessage();
		email.setFrom(properties.fromAddress());
		email.setTo(message.recipientAddress());
		email.setSubject(SUBJECT_FORMAT.formatted(message.alertSummaries().size()));
		email.setText(BODY_HEADER + LINE_PREFIX + String.join(LINE_PREFIX, message.alertSummaries()));
		sender.send(email);
	}

}
