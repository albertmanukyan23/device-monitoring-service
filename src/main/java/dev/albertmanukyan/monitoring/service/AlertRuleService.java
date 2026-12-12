package dev.albertmanukyan.monitoring.service;

import dev.albertmanukyan.monitoring.dto.request.CreateAlertRuleRequest;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlertRuleService {

	private static final String RESOURCE_NAME = "Alert rule";
	private static final String SORT_PROPERTY = "id";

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
	public PageResponse<AlertRuleResponse> list(Long deviceId, int page, int size) {
		Long userId = currentUser.id();
		PageRequest pageRequest = PageRequest.of(page, size, Sort.by(SORT_PROPERTY));
		Page<AlertRule> rules = deviceId == null
				? alertRuleRepository.findByDeviceManagerId(userId, pageRequest)
				: alertRuleRepository.findByDeviceIdAndDeviceManagerId(deviceId, userId, pageRequest);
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
		// a disabled rule is no longer evaluated, so its open alert would otherwise never close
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

	// rules feeding evaluation are locked in id order, serialising concurrent metrics for the same rules
	@Transactional(propagation = Propagation.MANDATORY)
	public List<AlertRule> findRulesForEvaluation(Long deviceId, String metricName) {
		return alertRuleRepository.findByDeviceIdAndMetricNameAndEnabledTrueOrderByIdAsc(deviceId, metricName);
	}

	// changes lock the rule before touching its alerts: the same order as evaluation, so the two cannot deadlock.
	// Ownership is checked after the lock, because locking a join with the device would lock the device row too
	private AlertRule findOwnedRuleForUpdate(Long id) {
		return alertRuleRepository.findForUpdateById(id)
				.filter(rule -> rule.getDevice().isManagedBy(currentUser.id()))
				.orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
	}

	private static ConflictException duplicateCondition(Long deviceId, String metricName, RuleOperator operator,
			BigDecimal threshold) {
		return new ConflictException(ErrorMessages.ALERT_RULE_ALREADY_EXISTS.formatted(metricName, operator,
				threshold.toPlainString(), deviceId));
	}

}
