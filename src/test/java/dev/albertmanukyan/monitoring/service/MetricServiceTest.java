package dev.albertmanukyan.monitoring.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.request.MetricRequest;
import dev.albertmanukyan.monitoring.dto.response.MetricResponse;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.exception.ConflictException;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.mapper.MetricMapper;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.model.Metric;
import dev.albertmanukyan.monitoring.repository.MetricRepository;
import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MetricServiceTest {

	private final Faker faker = new Faker();

	@Mock
	private MetricRepository metricRepository;

	@Mock
	private DeviceService deviceService;

	@Mock
	private AlertEvaluationService alertEvaluationService;

	private MetricService metricService;

	@BeforeEach
	void createService() {
		metricService = new MetricService(metricRepository, new MetricMapper(), deviceService, alertEvaluationService);
	}

	@Test
	void record_activeDevice_savesMetric() {
		long deviceId = faker.number().randomNumber();
		Device device = newDevice();
		MetricRequest request = randomMetricRequest();
		when(deviceService.findDeviceForMetric(deviceId)).thenReturn(device);
		when(metricRepository.save(any(Metric.class))).thenAnswer(invocation -> invocation.getArgument(0));

		MetricResponse response = metricService.record(deviceId, request);

		ArgumentCaptor<Metric> saved = ArgumentCaptor.forClass(Metric.class);
		verify(metricRepository).save(saved.capture());
		assertThat(saved.getValue().getDevice()).isSameAs(device);
		assertThat(saved.getValue().getName()).isEqualTo(request.name());
		assertThat(saved.getValue().getValue()).isEqualTo(request.value());
		assertThat(saved.getValue().getMeasuredAt()).isEqualTo(request.measuredAt());
		assertThat(response.name()).isEqualTo(request.name());
		verify(alertEvaluationService).evaluate(saved.getValue());
	}

	@Test
	void record_inactiveDevice_throwsConflictAndDoesNotSave() {
		long deviceId = faker.number().randomNumber();
		Device device = newDevice();
		device.deactivate();
		when(deviceService.findDeviceForMetric(deviceId)).thenReturn(device);

		assertThatThrownBy(() -> metricService.record(deviceId, randomMetricRequest()))
				.isInstanceOf(ConflictException.class)
				.hasMessage(ErrorMessages.DEVICE_INACTIVE.formatted(deviceId));

		verify(metricRepository, never()).save(any());
		verify(alertEvaluationService, never()).evaluate(any());
	}

	private Device newDevice() {
		return new Device(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), Map.of(), newManager());
	}

	private MetricRequest randomMetricRequest() {
		BigDecimal value = BigDecimal.valueOf(faker.number().randomDouble(2, 0, 100));
		return new MetricRequest(faker.options().option("temperature", "humidity"), value,
				faker.timeAndDate().past(1, TimeUnit.HOURS));
	}

	private User newManager() {
		return new User(faker.name().firstName(), faker.name().lastName(), faker.internet().emailAddress(),
				faker.hashing().sha256());
	}

}
