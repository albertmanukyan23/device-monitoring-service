package dev.albertmanukyan.monitoring.controller;

import dev.albertmanukyan.monitoring.dto.request.PageQuery;
import dev.albertmanukyan.monitoring.dto.response.AlertResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.service.AlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/alerts")
@Tag(name = "Alerts", description = "Alerts opened by rule evaluation")
public class AlertController {

	private final AlertService alertService;

	@GetMapping("/{id}")
	@Operation(summary = "Get an alert")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Alert found"),
			@ApiResponse(responseCode = "400", description = "Invalid id"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token"),
			@ApiResponse(responseCode = "404", description = "Alert not found")
	})
	public ResponseEntity<AlertResponse> get(@PathVariable @Positive Long id) {
		return ResponseEntity.ok(alertService.get(id));
	}

	@GetMapping
	@Operation(summary = "List alerts, optionally filtered by device, status and severity")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Page of alerts"),
			@ApiResponse(responseCode = "400", description = "Invalid parameters"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token")
	})
	public ResponseEntity<PageResponse<AlertResponse>> list(
			@RequestParam(required = false) @Positive Long deviceId,
			@RequestParam(required = false) AlertStatus status,
			@RequestParam(required = false) Severity severity,
			@Valid @ParameterObject PageQuery paging) {
		return ResponseEntity.ok(alertService.list(deviceId, status, severity, paging));
	}

}
