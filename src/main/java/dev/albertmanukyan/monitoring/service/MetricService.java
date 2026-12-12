package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.dto.request.MetricRequest;
import dev.albertmanukyan.monitoring.dto.response.MetricResponse;
import dev.albertmanukyan.monitoring.enums.DeviceStatus;
import dev.albertmanukyan.monitoring.exception.ConflictException;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.mapper.MetricMapper;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.Metric;
import dev.albertmanukyan.monitoring.repository.MetricRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MetricService {

	private final MetricRepository metricRepository;
	private final MetricMapper metricMapper;
	private final DeviceService deviceService;
	private final AlertEvaluationService alertEvaluationService;

	@Transactional
	public MetricResponse record(Long deviceId, MetricRequest request) {
		Device device = deviceService.findDeviceForMetric(deviceId);
		if (device.getStatus() == DeviceStatus.INACTIVE) {
			log.warn("Metric from inactive device {} rejected", deviceId);
			throw new ConflictException(ErrorMessages.DEVICE_INACTIVE.formatted(deviceId));
		}
		Metric metric = metricRepository.save(metricMapper.toEntity(request, device));
		log.debug("Metric {} recorded for device {}: {} = {}", metric.getId(), deviceId, metric.getName(),
				metric.getValue());
		alertEvaluationService.evaluate(metric);
		return metricMapper.toResponse(metric);
	}

}
