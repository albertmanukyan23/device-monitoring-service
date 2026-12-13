package dev.albertmanukyan.monitoring.controller;

import dev.albertmanukyan.monitoring.dto.request.DeviceRequest;
import dev.albertmanukyan.monitoring.dto.request.PageQuery;
import dev.albertmanukyan.monitoring.dto.response.DeviceResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.dto.response.RegisteredDeviceResponse;
import dev.albertmanukyan.monitoring.service.DeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/devices")
@Tag(name = "Devices", description = "Device registration and lifecycle")
public class DeviceController {

	private final DeviceService deviceService;

	@PostMapping
	@Operation(summary = "Register a device")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Device registered"),
			@ApiResponse(responseCode = "400", description = "Invalid request"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token")
	})
	public ResponseEntity<RegisteredDeviceResponse> create(@Valid @RequestBody DeviceRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(deviceService.create(request));
	}

	@GetMapping("/{id}")
	@Operation(summary = "Get a device")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Device found"),
			@ApiResponse(responseCode = "400", description = "Invalid id"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token"),
			@ApiResponse(responseCode = "404", description = "Device not found")
	})
	public ResponseEntity<DeviceResponse> get(@PathVariable @Positive Long id) {
		return ResponseEntity.ok(deviceService.get(id));
	}

	@GetMapping
	@Operation(summary = "List devices")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Page of the user's devices"),
			@ApiResponse(responseCode = "400", description = "Invalid parameters"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token")
	})
	public ResponseEntity<PageResponse<DeviceResponse>> list(@Valid @ParameterObject PageQuery paging) {
		return ResponseEntity.ok(deviceService.list(paging));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Update a device")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Device updated"),
			@ApiResponse(responseCode = "400", description = "Invalid request"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token"),
			@ApiResponse(responseCode = "404", description = "Device not found")
	})
	public ResponseEntity<DeviceResponse> update(
			@PathVariable @Positive Long id,
			@Valid @RequestBody DeviceRequest request) {
		return ResponseEntity.ok(deviceService.update(id, request));
	}

	@PostMapping("/{id}/activate")
	@Operation(summary = "Activate a device")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Device is active"),
			@ApiResponse(responseCode = "400", description = "Invalid id"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token"),
			@ApiResponse(responseCode = "404", description = "Device not found")
	})
	public ResponseEntity<DeviceResponse> activate(@PathVariable @Positive Long id) {
		return ResponseEntity.ok(deviceService.activate(id));
	}

	@PostMapping("/{id}/deactivate")
	@Operation(summary = "Deactivate a device")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Device is inactive"),
			@ApiResponse(responseCode = "400", description = "Invalid id"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token"),
			@ApiResponse(responseCode = "404", description = "Device not found")
	})
	public ResponseEntity<DeviceResponse> deactivate(@PathVariable @Positive Long id) {
		return ResponseEntity.ok(deviceService.deactivate(id));
	}

}
