package dev.albertmanukyan.monitoring.controller;

import dev.albertmanukyan.monitoring.dto.request.CreateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.request.PageQuery;
import dev.albertmanukyan.monitoring.dto.request.UpdateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.response.AlertRuleResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.service.AlertRuleService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/alert-rules")
@Tag(name = "Alert rules", description = "Threshold rules that open alerts")
public class AlertRuleController {

	private final AlertRuleService alertRuleService;

	@PostMapping
	@Operation(summary = "Create an alert rule")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Rule created"),
			@ApiResponse(responseCode = "400", description = "Invalid request"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token"),
			@ApiResponse(responseCode = "404", description = "Device not found"),
			@ApiResponse(responseCode = "409", description = "Rule with the same condition exists")
	})
	public ResponseEntity<AlertRuleResponse> create(@Valid @RequestBody CreateAlertRuleRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(alertRuleService.create(request));
	}

	@GetMapping("/{id}")
	@Operation(summary = "Get an alert rule")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Rule found"),
			@ApiResponse(responseCode = "400", description = "Invalid id"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token"),
			@ApiResponse(responseCode = "404", description = "Rule not found")
	})
	public ResponseEntity<AlertRuleResponse> get(@PathVariable @Positive Long id) {
		return ResponseEntity.ok(alertRuleService.get(id));
	}

	@GetMapping
	@Operation(summary = "List alert rules, optionally for one device")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Page of rules"),
			@ApiResponse(responseCode = "400", description = "Invalid parameters"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token")
	})
	public ResponseEntity<PageResponse<AlertRuleResponse>> list(
			@RequestParam(required = false) @Positive Long deviceId,
			@Valid @ParameterObject PageQuery paging) {
		return ResponseEntity.ok(alertRuleService.list(deviceId, paging));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Update an alert rule")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Rule updated"),
			@ApiResponse(responseCode = "400", description = "Invalid request"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token"),
			@ApiResponse(responseCode = "404", description = "Rule not found"),
			@ApiResponse(responseCode = "409", description = "Rule with the same condition exists")
	})
	public ResponseEntity<AlertRuleResponse> update(
			@PathVariable @Positive Long id,
			@Valid @RequestBody UpdateAlertRuleRequest request) {
		return ResponseEntity.ok(alertRuleService.update(id, request));
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "Delete an alert rule")
	@ApiResponses({
			@ApiResponse(responseCode = "204", description = "Rule deleted"),
			@ApiResponse(responseCode = "400", description = "Invalid id"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid token"),
			@ApiResponse(responseCode = "404", description = "Rule not found")
	})
	public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
		alertRuleService.delete(id);
		return ResponseEntity.noContent().build();
	}

}
