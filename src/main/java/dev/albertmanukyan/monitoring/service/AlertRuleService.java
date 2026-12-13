package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.dto.request.CreateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.request.PageQuery;
import dev.albertmanukyan.monitoring.dto.request.UpdateAlertRuleRequest;
import dev.albertmanukyan.monitoring.dto.response.AlertRuleResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.exception.ConflictException;
import dev.albertmanukyan.monitoring.exception.ErrorMessages;
import dev.albertmanukyan.monitoring.exception.ResourceNotFoundException;
import dev.albertmanukyan.monitoring.mapper.AlertRuleMapper;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.model.Device;
import dev.albertmanukyan.monitoring.repository.AlertRuleRepository;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlertRuleService {

	private static final String RESOURCE_NAME = "Alert rule";

	private final AlertRuleRepository alertRuleRepository;
	private final AlertRuleMapper alertRuleMapper;
	private final DeviceService deviceService;
	private final AlertService alertService;
	private final CurrentUser currentUser;

	@Transactional
	public AlertRuleResponse create(CreateAlertRuleRequest request) {
		Device device = deviceService.findOwnedDevice(request.deviceId());
		if (alertRuleRepository.existsByDeviceIdAndMetricNameAndOperatorAndThreshold(request.deviceId(),
				request.metricName(), request.operator(), request.threshold())) {
			throw duplicateCondition(request.deviceId(), request.metricName(), request.operator(), request.threshold());
		}
		AlertRule rule = alertRuleRepository.save(alertRuleMapper.toEntity(request, device));
		log.info("Alert rule {} created for device {}", rule.getId(), request.deviceId());
		return alertRuleMapper.toResponse(rule);
	}

	@Transactional(readOnly = true)
	public AlertRuleResponse get(Long id) {
		return alertRuleMapper.toResponse(alertRuleRepository.findByIdAndDeviceManagerId(id, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id)));
	}

	@Transactional(readOnly = true)
	public PageResponse<AlertRuleResponse> list(Long deviceId, PageQuery paging) {
		Long userId = currentUser.id();
		Pageable pageable = paging.toPageable();
		Page<AlertRule> rules = deviceId == null
				? alertRuleRepository.findByDeviceManagerId(userId, pageable)
				: alertRuleRepository.findByDeviceIdAndDeviceManagerId(deviceId, userId, pageable);
		return PageResponse.from(rules.map(alertRuleMapper::toResponse));
	}

	@Transactional
	public AlertRuleResponse update(Long id, UpdateAlertRuleRequest request) {
		AlertRule rule = findOwnedRuleForUpdate(id);
		Long deviceId = rule.getDevice().getId();
		if (alertRuleRepository.existsByDeviceIdAndMetricNameAndOperatorAndThresholdAndIdNot(deviceId,
				rule.getMetricName(), request.operator(), request.threshold(), id)) {
			throw duplicateCondition(deviceId, rule.getMetricName(), request.operator(), request.threshold());
		}
		alertRuleMapper.updateEntity(rule, request);

		if (!rule.isEnabled()) {
			alertService.closeOpenAlertForRule(id);
		}
		log.info("Alert rule {} updated (enabled={})", id, rule.isEnabled());
		return alertRuleMapper.toResponse(rule);
	}

	@Transactional
	public void delete(Long id) {
		AlertRule rule = findOwnedRuleForUpdate(id);
		alertService.closeOpenAlertForDeletedRule(id);
		alertRuleRepository.delete(rule);
		log.info("Alert rule {} deleted", id);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public List<AlertRule> findRulesForEvaluation(Long deviceId, String metricName) {
		return alertRuleRepository.findForUpdateByDeviceIdAndMetricNameAndEnabledTrueOrderByIdAsc(deviceId, metricName);
	}

	// locks only the rule row (not the device), before its alerts, the same order as evaluation, so no deadlock
	private AlertRule findOwnedRuleForUpdate(Long id) {
		return alertRuleRepository.findForUpdateByIdAndDeviceManagerId(id, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
	}

	private static ConflictException duplicateCondition(
			Long deviceId,
			String metricName,
			RuleOperator operator,
			BigDecimal threshold) {
		String message = ErrorMessages.ALERT_RULE_ALREADY_EXISTS.formatted(metricName, operator,
				threshold.toPlainString(), deviceId);
		return new ConflictException(message);
	}

}
