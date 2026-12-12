package dev.albertmanukyan.monitoring.mapper;

import dev.albertmanukyan.monitoring.dto.request.DeviceRequest;
import dev.albertmanukyan.monitoring.dto.response.DeviceResponse;
import dev.albertmanukyan.monitoring.dto.response.ManagerResponse;
import dev.albertmanukyan.monitoring.dto.response.RegisteredDeviceResponse;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class DeviceMapper {

	public Device toEntity(DeviceRequest request, User manager) {
		return new Device(request.name(), request.type(), request.location(), attributesOf(request), manager);
	}

	public void updateEntity(Device device, DeviceRequest request) {
		device.setName(request.name());
		device.setType(request.type());
		device.setLocation(request.location());
		device.setAttributes(new HashMap<>(attributesOf(request)));
	}

	public DeviceResponse toResponse(Device device) {
		return new DeviceResponse(device.getId(), device.getName(), device.getType(), device.getLocation(),
				Map.copyOf(device.getAttributes()), device.getStatus(), toManagerResponse(device.getManager()),
				device.getCreatedAt());
	}

	public RegisteredDeviceResponse toRegisteredResponse(Device device, String apiKey) {
		return new RegisteredDeviceResponse(device.getId(), device.getName(), device.getType(), device.getLocation(),
				Map.copyOf(device.getAttributes()), device.getStatus(), toManagerResponse(device.getManager()),
				device.getCreatedAt(), apiKey);
	}

	private static ManagerResponse toManagerResponse(User manager) {
		return new ManagerResponse(manager.getId(), manager.getName(), manager.getSurname(), manager.getEmail());
	}

	private static Map<String, String> attributesOf(DeviceRequest request) {
		return request.attributes() == null ? Map.of() : request.attributes();
	}

}
