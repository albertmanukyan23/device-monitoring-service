package dev.albertmanukyan.monitoring.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

	// one injectable time source for business times (alert closing, outbox retries), so tests can control it
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

}
