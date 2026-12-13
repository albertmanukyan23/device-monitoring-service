package dev.albertmanukyan.monitoring;

import dev.albertmanukyan.monitoring.config.properties.JwtProperties;
import dev.albertmanukyan.monitoring.config.properties.NotificationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
@EnableConfigurationProperties({JwtProperties.class, NotificationProperties.class})
public class DeviceMonitoringServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(DeviceMonitoringServiceApplication.class, args);
	}

}
