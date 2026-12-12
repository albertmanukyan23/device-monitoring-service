package dev.albertmanukyan.monitoring.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.request.DeviceRequest;
import dev.albertmanukyan.monitoring.dto.response.DeviceResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.dto.response.RegisteredDeviceResponse;
import dev.albertmanukyan.monitoring.enums.DeviceStatus;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.exception.ResourceNotFoundException;
import dev.albertmanukyan.monitoring.mapper.DeviceMapper;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.DeviceRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class DeviceServiceTest {

	private static final String DEVICE_RESOURCE = "Device";
	private static final int SECOND_PAGE = 1;
	private static final int PAGE_SIZE = 2;
	private static final PageRequest SECOND_PAGE_BY_ID = PageRequest.of(SECOND_PAGE, PAGE_SIZE, Sort.by("id"));

	private final Faker faker = new Faker();

	@Mock
	private DeviceRepository deviceRepository;

	@Mock
	private DeviceKeyService deviceKeyService;

	@Mock
	private AlertService alertService;

	@Mock
	private UserService userService;

	@Mock
	private CurrentUser currentUser;

	private final long userId = faker.number().positive();

	private DeviceService deviceService;

	@BeforeEach
	void createService() {
		deviceService = new DeviceService(deviceRepository, new DeviceMapper(), deviceKeyService, alertService,
				userService, currentUser);
		when(currentUser.id()).thenReturn(userId);
	}

	@Test
	void create_validRequest_savesActiveDevice() {
		DeviceRequest request = randomDeviceRequest();
		String apiKey = faker.internet().uuid();
		User manager = newManager();
		when(userService.findUser(userId)).thenReturn(manager);
		String apiKeyHash = faker.hashing().sha256();
		when(deviceKeyService.generateKey()).thenReturn(apiKey);
		when(deviceKeyService.hash(apiKey)).thenReturn(apiKeyHash);
		when(deviceRepository.save(any(Device.class))).thenAnswer(invocation -> invocation.getArgument(0));

		RegisteredDeviceResponse response = deviceService.create(request);

		ArgumentCaptor<Device> saved = ArgumentCaptor.forClass(Device.class);
		verify(deviceRepository).save(saved.capture());
		assertThat(saved.getValue().getName()).isEqualTo(request.name());
		assertThat(saved.getValue().getType()).isEqualTo(request.type());
		assertThat(saved.getValue().getLocation()).isEqualTo(request.location());
		assertThat(saved.getValue().getAttributes()).isEqualTo(request.attributes());
		assertThat(saved.getValue().getApiKeyHash()).isEqualTo(apiKeyHash);
		assertThat(saved.getValue().getManager()).isSameAs(manager);
		assertThat(saved.getValue().getStatus()).isEqualTo(DeviceStatus.ACTIVE);
		assertThat(response.status()).isEqualTo(DeviceStatus.ACTIVE);
		assertThat(response.apiKey()).isEqualTo(apiKey);
		assertThat(response.manager().email()).isEqualTo(manager.getEmail());
	}

	@Test
	void findOwnedDevice_unknownOrForeignId_throwsNotFound() {
		long id = faker.number().randomNumber();
		when(deviceRepository.findByIdAndManagerId(id, userId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> deviceService.findOwnedDevice(id))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessage(ErrorMessages.RESOURCE_NOT_FOUND.formatted(DEVICE_RESOURCE, id));
	}

	@Test
	void update_existingDevice_appliesAllFields() {
		long id = faker.number().randomNumber();
		Device device = newDevice();
		DeviceRequest request = randomDeviceRequest();
		when(deviceRepository.findByIdAndManagerId(id, userId)).thenReturn(Optional.of(device));

		DeviceResponse response = deviceService.update(id, request);

		assertThat(device.getName()).isEqualTo(request.name());
		assertThat(device.getType()).isEqualTo(request.type());
		assertThat(device.getLocation()).isEqualTo(request.location());
		assertThat(device.getAttributes()).isEqualTo(request.attributes());
		assertThat(response.name()).isEqualTo(request.name());
	}

	@Test
	void deactivate_activeDevice_setsInactive() {
		long id = faker.number().randomNumber();
		Device device = newDevice();
		when(deviceRepository.findForUpdateByIdAndManagerId(id, userId)).thenReturn(Optional.of(device));

		DeviceResponse response = deviceService.deactivate(id);

		assertThat(device.getStatus()).isEqualTo(DeviceStatus.INACTIVE);
		assertThat(response.status()).isEqualTo(DeviceStatus.INACTIVE);
		verify(alertService).closeOpenAlertsForDevice(id);
	}

	@Test
	void activate_inactiveDevice_setsActive() {
		long id = faker.number().randomNumber();
		Device device = newDevice();
		device.deactivate();
		when(deviceRepository.findByIdAndManagerId(id, userId)).thenReturn(Optional.of(device));

		DeviceResponse response = deviceService.activate(id);

		assertThat(device.getStatus()).isEqualTo(DeviceStatus.ACTIVE);
		assertThat(response.status()).isEqualTo(DeviceStatus.ACTIVE);
	}

	@Test
	void list_pageAndSize_queriesSortedById() {
		long totalDevices = PAGE_SIZE + 1;
		when(deviceRepository.findByManagerId(userId, SECOND_PAGE_BY_ID))
				.thenReturn(new PageImpl<>(List.of(newDevice()), SECOND_PAGE_BY_ID, totalDevices));

		PageResponse<DeviceResponse> response = deviceService.list(SECOND_PAGE, PAGE_SIZE);

		assertThat(response.content()).hasSize(1);
		assertThat(response.page()).isEqualTo(SECOND_PAGE);
		assertThat(response.totalElements()).isEqualTo(totalDevices);
		assertThat(response.totalPages()).isEqualTo(2);
	}

	private Device newDevice() {
		DeviceRequest request = randomDeviceRequest();
		return new Device(request.name(), request.type(), request.location(), request.attributes(), newManager());
	}

	private DeviceRequest randomDeviceRequest() {
		return new DeviceRequest(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), Map.of("serialNumber", faker.device().serial()));
	}

	private User newManager() {
		return new User(faker.name().firstName(), faker.name().lastName(), faker.internet().emailAddress(),
				faker.hashing().sha256());
	}

}
