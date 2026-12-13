package dev.albertmanukyan.monitoring.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import dev.albertmanukyan.monitoring.dto.request.RegisterUserRequest;
import dev.albertmanukyan.monitoring.dto.response.UserResponse;
import dev.albertmanukyan.monitoring.model.User;
import net.datafaker.Faker;
import org.junit.jupiter.api.Test;

class UserMapperTest {

	private final Faker faker = new Faker();

	private final UserMapper userMapper = new UserMapper();

	@Test
	void toEntity_usesGivenEmailAndHashInsteadOfRequestValues() {
		RegisterUserRequest request = new RegisterUserRequest(faker.name().firstName(), faker.name().lastName(),
				faker.internet().emailAddress(), faker.credentials().password(8, 72));
		String normalizedEmail = faker.internet().emailAddress();
		String passwordHash = faker.hashing().sha256();

		User user = userMapper.toEntity(request, normalizedEmail, passwordHash);

		assertThat(user.getName()).isEqualTo(request.name());
		assertThat(user.getSurname()).isEqualTo(request.surname());
		assertThat(user.getEmail()).isEqualTo(normalizedEmail);
		assertThat(user.getPasswordHash()).isEqualTo(passwordHash);
	}

	@Test
	void toResponse_copiesPublicFields() {
		User user = new User(faker.name().firstName(), faker.name().lastName(), faker.internet().emailAddress(),
				faker.hashing().sha256());

		UserResponse response = userMapper.toResponse(user);

		assertThat(response.name()).isEqualTo(user.getName());
		assertThat(response.surname()).isEqualTo(user.getSurname());
		assertThat(response.email()).isEqualTo(user.getEmail());
	}

}
