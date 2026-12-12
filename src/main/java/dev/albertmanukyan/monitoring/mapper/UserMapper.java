package dev.albertmanukyan.monitoring.mapper;

import dev.albertmanukyan.monitoring.dto.request.RegisterUserRequest;
import dev.albertmanukyan.monitoring.dto.response.UserResponse;
import dev.albertmanukyan.monitoring.model.User;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

	public User toEntity(RegisterUserRequest request, String email, String passwordHash) {
		return new User(request.name(), request.surname(), email, passwordHash);
	}

	public UserResponse toResponse(User user) {
		return new UserResponse(user.getId(), user.getName(), user.getSurname(), user.getEmail(), user.getCreatedAt());
	}

}
