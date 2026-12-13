package dev.albertmanukyan.monitoring.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.request.MetricRequest;
import dev.albertmanukyan.monitoring.dto.response.MetricResponse;
import dev.albertmanukyan.monitoring.model.Device;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import net.datafaker.Faker;
import org.junit.jupiter.api.Test;

class MetricMapperTest {

	private final Faker faker = new Faker();

	private final MetricMapper metricMapper = new MetricMapper();

	@Test
	void toEntityAndResponse_copyAllFields() {
		Device device = mock(Device.class);
		when(device.getId()).thenReturn(faker.number().randomNumber() + 1);
		MetricRequest request = new MetricRequest("temperature", BigDecimal.valueOf(faker.number().randomDouble(1, 0,
				100)), Instant.now().truncatedTo(ChronoUnit.SECONDS));

		MetricResponse response = metricMapper.toResponse(metricMapper.toEntity(request, device));

		assertThat(response.deviceId()).isEqualTo(device.getId());
		assertThat(response.name()).isEqualTo(request.name());
		assertThat(response.value()).isEqualTo(request.value());
		assertThat(response.measuredAt()).isEqualTo(request.measuredAt());
	}

}
