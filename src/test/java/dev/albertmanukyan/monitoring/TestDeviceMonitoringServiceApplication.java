package dev.albertmanukyan.monitoring;

import dev.albertmanukyan.monitoring.config.TestcontainersConfiguration;
import org.springframework.boot.SpringApplication;

public class TestDeviceMonitoringServiceApplication {

	static void main(String[] args) {
		SpringApplication.from(DeviceMonitoringServiceApplication::main)
				.with(TestcontainersConfiguration.class)
				.run(args);
	}

}
