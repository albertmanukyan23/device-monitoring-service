package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.dto.request.DeviceRequest;
import dev.albertmanukyan.monitoring.dto.response.DeviceResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.dto.response.RegisteredDeviceResponse;
import dev.albertmanukyan.monitoring.exception.ResourceNotFoundException;
import dev.albertmanukyan.monitoring.mapper.DeviceMapper;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.repository.DeviceRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceService {

	private static final String RESOURCE_NAME = "Device";
	private static final String SORT_PROPERTY = "id";

	private final DeviceRepository deviceRepository;
	private final DeviceMapper deviceMapper;
	private final DeviceKeyService deviceKeyService;
	private final AlertService alertService;
	private final UserService userService;
	private final CurrentUser currentUser;

	@Transactional
	public RegisteredDeviceResponse create(DeviceRequest request) {
		Device device = deviceMapper.toEntity(request, userService.findUser(currentUser.id()));
		String apiKey = deviceKeyService.generateKey();
		device.issueApiKey(deviceKeyService.hash(apiKey));
		Device saved = deviceRepository.save(device);
		log.info("Device {} registered by user {}", saved.getId(), saved.getManager().getId());
		return deviceMapper.toRegisteredResponse(saved, apiKey);
	}

	@Transactional(readOnly = true)
	public DeviceResponse get(Long id) {
		return deviceMapper.toResponse(findOwnedDevice(id));
	}

	@Transactional(readOnly = true)
	public PageResponse<DeviceResponse> list(int page, int size) {
		PageRequest pageRequest = PageRequest.of(page, size, Sort.by(SORT_PROPERTY));
		return PageResponse.from(deviceRepository.findByManagerId(currentUser.id(), pageRequest)
				.map(deviceMapper::toResponse));
	}

	@Transactional
	public DeviceResponse update(Long id, DeviceRequest request) {
		Device device = findOwnedDevice(id);
		deviceMapper.updateEntity(device, request);
		log.info("Device {} updated", id);
		return deviceMapper.toResponse(device);
	}

	@Transactional
	public DeviceResponse activate(Long id) {
		Device device = findOwnedDevice(id);
		device.activate();
		log.info("Device {} activated", id);
		return deviceMapper.toResponse(device);
	}

	@Transactional
	public DeviceResponse deactivate(Long id) {
		Device device = findOwnedDeviceForUpdate(id);
		device.deactivate();
		int closedAlerts = alertService.closeOpenAlertsForDevice(id);
		log.info("Device {} deactivated, {} open alert(s) closed", id, closedAlerts);
		return deviceMapper.toResponse(device);
	}

	@Transactional(readOnly = true)
	public Optional<Long> findIdByApiKey(String apiKey) {
		return deviceRepository.findByApiKeyHash(deviceKeyService.hash(apiKey)).map(Device::getId);
	}

	// the shared lock lets metrics of one device run in parallel but makes a concurrent deactivation wait
	@Transactional(propagation = Propagation.MANDATORY)
	public Device findDeviceForMetric(Long id) {
		return deviceRepository.findForShareById(id)
				.orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
	}

	// a device of another manager answers like a missing one, so its id is not revealed
	public Device findOwnedDevice(Long id) {
		return deviceRepository.findByIdAndManagerId(id, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
	}

	// the exclusive lock waits for metrics being recorded right now, so none of them can open an alert
	// after deactivation has closed the device alerts
	private Device findOwnedDeviceForUpdate(Long id) {
		return deviceRepository.findForUpdateByIdAndManagerId(id, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
	}

}
