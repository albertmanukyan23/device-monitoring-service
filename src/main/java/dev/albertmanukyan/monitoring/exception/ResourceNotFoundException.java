package dev.albertmanukyan.monitoring.exception;

public class ResourceNotFoundException extends RuntimeException {

	public ResourceNotFoundException(String resource, Long id) {
		super(ErrorMessages.RESOURCE_NOT_FOUND.formatted(resource, id));
	}

}
