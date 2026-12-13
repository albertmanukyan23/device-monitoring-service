package dev.albertmanukyan.monitoring.service.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.config.properties.NotificationProperties;
import dev.albertmanukyan.monitoring.dto.notification.NotificationMessage;
import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import dev.albertmanukyan.monitoring.enums.Severity;
import java.time.Duration;
import java.util.List;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(MockitoExtension.class)
class EmailNotificationSenderTest {

	private final Faker faker = new Faker();

	@Mock
	private ObjectProvider<JavaMailSender> mailSenderProvider;

	private NotificationProperties properties;

	private EmailNotificationSender emailSender;

	@BeforeEach
	void createSender() {
		properties = new NotificationProperties(NotificationChannel.EMAIL, Severity.CRITICAL, 10, Duration.ofMinutes(2),
				5, Duration.ofMinutes(1), faker.internet().emailAddress());
		emailSender = new EmailNotificationSender(mailSenderProvider, properties);
	}

	@Test
	void send_smtpConfigured_sendsOneEmailListingAllAlerts() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
		NotificationMessage message = newMessage();

		emailSender.send(message);

		ArgumentCaptor<SimpleMailMessage> email = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(email.capture());
		assertThat(email.getValue().getFrom()).isEqualTo(properties.fromAddress());
		assertThat(email.getValue().getTo()).containsExactly(message.recipientAddress());
		assertThat(email.getValue().getSubject()).isEqualTo("2 new device alert(s)");
		assertThat(email.getValue().getText()).contains(message.alertSummaries());
	}

	@Test
	void send_smtpNotConfigured_sendsNothing() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		when(mailSenderProvider.getIfAvailable()).thenReturn(null);

		emailSender.send(newMessage());

		verify(mailSender, never()).send(any(SimpleMailMessage.class));
	}

	private NotificationMessage newMessage() {
		return new NotificationMessage(faker.number().randomNumber(), faker.internet().emailAddress(),
				NotificationChannel.EMAIL, List.of(faker.lorem().sentence(), faker.lorem().sentence()),
				List.of(1L, 2L));
	}

}
