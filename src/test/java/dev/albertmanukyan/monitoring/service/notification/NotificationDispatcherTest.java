package dev.albertmanukyan.monitoring.service.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.notification.NotificationMessage;
import dev.albertmanukyan.monitoring.enums.NotificationChannel;
import java.util.List;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;

@ExtendWith(MockitoExtension.class)
class NotificationDispatcherTest {

	private final Faker faker = new Faker();

	@Mock
	private NotificationService notificationService;

	private NotificationSender emailSender;

	private NotificationDispatcher dispatcher;

	@BeforeEach
	void createDispatcher() {
		emailSender = mock(NotificationSender.class);
		when(emailSender.channel()).thenReturn(NotificationChannel.EMAIL);
		dispatcher = new NotificationDispatcher(notificationService, List.of(emailSender));
	}

	@Test
	void dispatch_emailMessage_sendsAndMarksSent() {
		NotificationMessage message = newMessage(NotificationChannel.EMAIL);
		when(notificationService.claimMessages()).thenReturn(List.of(message));

		dispatcher.dispatch();

		verify(emailSender).send(message);
		verify(notificationService).markSent(message.outboxIds());
	}

	@Test
	void dispatch_unsupportedChannel_marksUnsupportedWithoutSending() {
		NotificationMessage message = newMessage(NotificationChannel.SMS);
		when(notificationService.claimMessages()).thenReturn(List.of(message));

		dispatcher.dispatch();

		verify(emailSender, never()).send(any());
		verify(notificationService).markUnsupported(message.outboxIds(), "Channel SMS is not supported yet");
	}

	@Test
	void dispatch_senderFails_marksFailedAndContinues() {
		NotificationMessage failing = newMessage(NotificationChannel.EMAIL);
		NotificationMessage succeeding = newMessage(NotificationChannel.EMAIL);
		String error = faker.lorem().sentence();
		when(notificationService.claimMessages()).thenReturn(List.of(failing, succeeding));
		doThrow(new MailSendException(error)).when(emailSender).send(failing);

		dispatcher.dispatch();

		verify(notificationService).markFailed(failing.outboxIds(), error);
		verify(notificationService).markSent(succeeding.outboxIds());
	}

	private NotificationMessage newMessage(NotificationChannel channel) {
		return new NotificationMessage(faker.number().randomNumber(), faker.internet().emailAddress(), channel,
				List.of(faker.lorem().sentence()), List.of(faker.number().randomNumber()));
	}

}
