package dev.albertmanukyan.monitoring.controller;

import dev.albertmanukyan.monitoring.dto.request.MetricRequest;
import dev.albertmanukyan.monitoring.dto.response.MetricResponse;
import dev.albertmanukyan.monitoring.service.MetricService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/metrics")
@SecurityRequirement(name = "deviceKey")
@Tag(name = "Metrics", description = "Readings sent by devices")
public class MetricController {

	private final MetricService metricService;

	@PostMapping
	@Operation(summary = "Submit a metric reading")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Metric recorded"),
			@ApiResponse(responseCode = "400", description = "Invalid request"),
			@ApiResponse(responseCode = "401", description = "Missing or unknown device key"),
			@ApiResponse(responseCode = "409", description = "Device is inactive")
	})
	public ResponseEntity<MetricResponse> record(
			@AuthenticationPrincipal Long deviceId,
			@Valid @RequestBody MetricRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(metricService.record(deviceId, request));
	}

}
