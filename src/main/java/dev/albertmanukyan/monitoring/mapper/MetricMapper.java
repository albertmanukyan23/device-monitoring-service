package dev.albertmanukyan.monitoring.mapper;

import dev.albertmanukyan.monitoring.dto.request.MetricRequest;
import dev.albertmanukyan.monitoring.dto.response.MetricResponse;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.Metric;
import org.springframework.stereotype.Component;

@Component
public class MetricMapper {

	public Metric toEntity(MetricRequest request, Device device) {
		return new Metric(device, request.name(), request.value(), request.measuredAt());
	}

	public MetricResponse toResponse(Metric metric) {
		return new MetricResponse(metric.getId(), metric.getDevice().getId(), metric.getName(), metric.getValue(),
				metric.getMeasuredAt());
	}

}
