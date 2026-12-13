package dev.albertmanukyan.monitoring.config;

import dev.albertmanukyan.monitoring.enums.DeviceType;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.model.User;
import dev.albertmanukyan.monitoring.repository.AlertInstanceRepository;
import dev.albertmanukyan.monitoring.repository.AlertRuleRepository;
import dev.albertmanukyan.monitoring.repository.DeviceRepository;
import dev.albertmanukyan.monitoring.repository.MetricRepository;
import dev.albertmanukyan.monitoring.repository.NotificationOutboxRepository;
import dev.albertmanukyan.monitoring.repository.UserRepository;
import java.util.Locale;
import java.util.Map;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

// tests call the notification dispatcher directly; the first scheduled run comes after a day, so it never races them
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "notifications.poll-interval=PT24H")
public abstract class IntegrationTest {

	protected static final Faker FAKER = new Faker();

	@Autowired
	protected MockMvc mockMvc;

	@Autowired
	protected JsonMapper jsonMapper;

	@Autowired
	protected NotificationOutboxRepository notificationOutboxRepository;

	@Autowired
	protected AlertInstanceRepository alertInstanceRepository;

	@Autowired
	protected MetricRepository metricRepository;

	@Autowired
	protected AlertRuleRepository alertRuleRepository;

	@Autowired
	protected DeviceRepository deviceRepository;

	@Autowired
	protected UserRepository userRepository;

	@BeforeEach
	void cleanDatabase() {
		notificationOutboxRepository.deleteAll();
		alertInstanceRepository.deleteAll();
		metricRepository.deleteAll();
		alertRuleRepository.deleteAll();
		deviceRepository.deleteAll();
		userRepository.deleteAll();
	}

	protected User saveManager() {
		return userRepository.save(new User(FAKER.name().firstName(), FAKER.name().lastName(),
				FAKER.internet().emailAddress().toLowerCase(Locale.ROOT), FAKER.hashing().sha256()));
	}

	protected Device newDevice(User manager) {
		Device device = new Device(FAKER.device().modelName(), FAKER.options().option(DeviceType.class),
				FAKER.address().fullAddress(), Map.of("serialNumber", FAKER.device().serial()), manager);
		device.issueApiKey(FAKER.hashing().sha256());
		return device;
	}

	protected Device saveDevice(User manager) {
		return deviceRepository.save(newDevice(manager));
	}

	// far above any id a test creates
	protected static long unknownId() {
		return FAKER.number().numberBetween(1_000_000L, 2_000_000L);
	}

}
