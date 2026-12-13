package dev.albertmanukyan.monitoring.service.notification;

import dev.albertmanukyan.monitoring.dto.notification.NotificationMessage;
import dev.albertmanukyan.monitoring.enums.NotificationChannel;

// one strategy per delivery channel; a channel without an implementation is reported as not supported
interface NotificationSender {

	NotificationChannel channel();

	void send(NotificationMessage message);

}
