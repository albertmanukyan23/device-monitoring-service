package dev.albertmanukyan.monitoring.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.albertmanukyan.monitoring.dto.request.DeviceRequest;
import dev.albertmanukyan.monitoring.dto.response.DeviceResponse;
import dev.albertmanukyan.monitoring.dto.response.ManagerResponse;
import dev.albertmanukyan.monitoring.dto.response.RegisteredDeviceResponse;
import dev.albertmanukyan.monitoring.enums.DeviceStatus;
import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import java.util.Map;
import net.datafaker.Faker;
import org.junit.jupiter.api.Test;

class DeviceMapperTest {

	private final Faker faker = new Faker();

	private final DeviceMapper deviceMapper = new DeviceMapper();

	@Test
	void toEntity_withoutAttributes_createsActiveDeviceWithEmptyAttributes() {
		User manager = newManager();
		DeviceRequest request = new DeviceRequest(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), null);

		Device device = deviceMapper.toEntity(request, manager);

		assertThat(device.getName()).isEqualTo(request.name());
		assertThat(device.getType()).isEqualTo(request.type());
		assertThat(device.getLocation()).isEqualTo(request.location());
		assertThat(device.getAttributes()).isEmpty();
		assertThat(device.getStatus()).isEqualTo(DeviceStatus.ACTIVE);
		assertThat(device.getManager()).isSameAs(manager);
	}

	@Test
	void updateEntity_replacesEditableFieldsAndKeepsManager() {
		User manager = newManager();
		Device device = deviceMapper.toEntity(randomRequest(), manager);
		DeviceRequest request = randomRequest();

		deviceMapper.updateEntity(device, request);

		assertThat(device.getName()).isEqualTo(request.name());
		assertThat(device.getType()).isEqualTo(request.type());
		assertThat(device.getLocation()).isEqualTo(request.location());
		assertThat(device.getAttributes()).isEqualTo(request.attributes());
		assertThat(device.getManager()).isSameAs(manager);
	}

	@Test
	void toRegisteredResponse_includesManagerAndPlainKey() {
		User manager = newManager();
		Device device = deviceMapper.toEntity(randomRequest(), manager);
		String apiKey = faker.internet().uuid();

		RegisteredDeviceResponse response = deviceMapper.toRegisteredResponse(device, apiKey);

		assertThat(response.name()).isEqualTo(device.getName());
		assertThat(response.attributes()).isEqualTo(device.getAttributes());
		assertThat(response.status()).isEqualTo(DeviceStatus.ACTIVE);
		assertThat(response.manager()).isEqualTo(new ManagerResponse(manager.getId(), manager.getName(),
				manager.getSurname(), manager.getEmail()));
		assertThat(response.apiKey()).isEqualTo(apiKey);
	}

	@Test
	void toResponse_returnsCopyOfAttributes() {
		Device device = deviceMapper.toEntity(randomRequest(), newManager());

		DeviceResponse response = deviceMapper.toResponse(device);
		device.getAttributes().clear();

		assertThat(response.attributes()).isNotEmpty();
	}

	private DeviceRequest randomRequest() {
		return new DeviceRequest(faker.device().modelName(), faker.options().option(DeviceType.class),
				faker.address().fullAddress(), Map.of("serialNumber", faker.device().serial()));
	}

	private User newManager() {
		User manager = mock(User.class);
		when(manager.getId()).thenReturn(faker.number().randomNumber() + 1);
		when(manager.getName()).thenReturn(faker.name().firstName());
		when(manager.getSurname()).thenReturn(faker.name().lastName());
		when(manager.getEmail()).thenReturn(faker.internet().emailAddress());
		return manager;
	}

}
