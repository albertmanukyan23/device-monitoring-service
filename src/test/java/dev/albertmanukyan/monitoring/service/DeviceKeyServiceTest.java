package dev.albertmanukyan.monitoring.service;

import static org.assertj.core.api.Assertions.assertThat;

import net.datafaker.Faker;
import org.junit.jupiter.api.Test;

class DeviceKeyServiceTest {

	private static final String SHA_256_HEX = "^[0-9a-f]{64}$";

	private final Faker faker = new Faker();
	private final DeviceKeyService deviceKeyService = new DeviceKeyService();

	@Test
	void generateKey_returnsPrefixedUniqueKeys() {
		String first = deviceKeyService.generateKey();
		String second = deviceKeyService.generateKey();

		assertThat(first).startsWith(DeviceKeyService.KEY_PREFIX);
		assertThat(second).startsWith(DeviceKeyService.KEY_PREFIX);
		assertThat(first).isNotEqualTo(second);
	}

	@Test
	void hash_sameKey_returnsSameSha256Hex() {
		String key = faker.internet().uuid();
		String otherKey = faker.internet().uuid();

		String hash = deviceKeyService.hash(key);

		assertThat(hash).matches(SHA_256_HEX);
		assertThat(deviceKeyService.hash(key)).isEqualTo(hash);
		assertThat(deviceKeyService.hash(otherKey)).isNotEqualTo(hash);
	}

}
