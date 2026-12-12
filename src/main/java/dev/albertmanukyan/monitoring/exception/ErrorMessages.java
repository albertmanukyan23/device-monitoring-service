package dev.albertmanukyan.monitoring.exception;

public final class ErrorMessages {

	public static final String USER_EMAIL_ALREADY_EXISTS = "User with email %s already exists";
	public static final String INVALID_CREDENTIALS = "Invalid email or password";
	public static final String VALIDATION_FAILED = "Request validation failed";
	public static final String RESOURCE_NOT_FOUND = "%s with id %d not found";
	public static final String METRIC_NAME_FORMAT = "must be lower snake_case, e.g. battery_level";
	public static final String ALERT_RULE_ALREADY_EXISTS = "Alert rule %s %s %s already exists for device %d";
	public static final String DATA_CONFLICT = "Request conflicts with existing data";
	public static final String DEVICE_INACTIVE = "Device %d is inactive";
	public static final String INVALID_TOKEN_SUBJECT = "Token does not belong to an existing user";
	public static final String MISSING_OR_INVALID_TOKEN = "Missing or invalid access token";
	public static final String MISSING_OR_INVALID_DEVICE_KEY = "Missing or invalid device key";
	public static final String INTERNAL_ERROR = "Unexpected error";

	private ErrorMessages() {
	}

}
