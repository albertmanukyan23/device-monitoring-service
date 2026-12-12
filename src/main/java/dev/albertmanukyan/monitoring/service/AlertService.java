package dev.albertmanukyan.monitoring.service;

import static dev.albertmanukyan.monitoring.repository.specification.AlertInstanceSpecifications.hasDevice;
import static dev.albertmanukyan.monitoring.repository.specification.AlertInstanceSpecifications.hasSeverity;
import static dev.albertmanukyan.monitoring.repository.specification.AlertInstanceSpecifications.hasStatus;
import static dev.albertmanukyan.monitoring.repository.specification.AlertInstanceSpecifications.ownedBy;

import dev.albertmanukyan.monitoring.dto.response.AlertResponse;
import dev.albertmanukyan.monitoring.dto.response.PageResponse;
import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.exception.ResourceNotFoundException;
import dev.albertmanukyan.monitoring.mapper.AlertMapper;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import dev.albertmanukyan.monitoring.model.AlertRule;
import dev.albertmanukyan.monitoring.repository.AlertInstanceRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlertService {

	private static final String RESOURCE_NAME = "Alert";
	private static final String SORT_PROPERTY = "id";

	private final AlertInstanceRepository alertInstanceRepository;
	private final AlertMapper alertMapper;
	private final NotificationService notificationService;
	private final Clock clock;
	private final CurrentUser currentUser;

	@Transactional(readOnly = true)
	public AlertResponse get(Long id) {
		return alertInstanceRepository.findByIdAndDeviceManagerId(id, currentUser.id())
				.map(alertMapper::toResponse)
				.orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
	}

	@Transactional(readOnly = true)
	public PageResponse<AlertResponse> list(Long deviceId, AlertStatus status, Severity severity, int page,
			int size) {
		Specification<AlertInstance> filter = ownedBy(currentUser.id());
		if (deviceId != null) {
			filter = filter.and(hasDevice(deviceId));
		}
		if (status != null) {
			filter = filter.and(hasStatus(status));
		}
		if (severity != null) {
			filter = filter.and(hasSeverity(severity));
		}
		PageRequest pageRequest = PageRequest.of(page, size, Sort.by(SORT_PROPERTY));
		return PageResponse.from(alertInstanceRepository.findAll(filter, pageRequest)
				.map(alertMapper::toResponse));
	}

	@Transactional(readOnly = true)
	public Map<Long, AlertInstance> findOpenAlertsByRuleId(Collection<Long> ruleIds) {
		return alertInstanceRepository.findByRuleIdInAndStatus(ruleIds, AlertStatus.OPEN).stream()
				.collect(Collectors.toMap(alert -> alert.getRule().getId(), Function.identity()));
	}

	@Transactional
	public void openAlerts(List<AlertRule> rules, BigDecimal triggerValue, Instant openedAt) {
		List<AlertInstance> opened = alertInstanceRepository.saveAll(rules.stream()
				.map(rule -> new AlertInstance(rule, triggerValue, openedAt))
				.toList());
		opened.forEach(alert -> log.info("Alert {} opened: rule {}, device {}, {} {} = {}", alert.getId(),
				alert.getRule().getId(), alert.getDevice().getId(), alert.getSeverity(), alert.getMetricName(),
				alert.getTriggerValue()));
		notificationService.enqueue(opened);
	}

	@Transactional
	public int closeOpenAlertsForDevice(Long deviceId) {
		Instant now = Instant.now(clock);
		List<AlertInstance> openAlerts = alertInstanceRepository.findByDeviceIdAndStatus(deviceId, AlertStatus.OPEN);
		openAlerts.forEach(alert -> alert.close(now));
		return openAlerts.size();
	}

	@Transactional
	public void closeOpenAlertForRule(Long ruleId) {
		alertInstanceRepository.findByRuleIdAndStatus(ruleId, AlertStatus.OPEN)
				.ifPresent(alert -> {
					alert.close(Instant.now(clock));
					log.info("Alert {} closed: rule {} disabled", alert.getId(), ruleId);
				});
	}

	// the closed alert must stop referencing the rule, otherwise Hibernate refuses to flush the rule deletion
	@Transactional
	public void closeOpenAlertForDeletedRule(Long ruleId) {
		alertInstanceRepository.findByRuleIdAndStatus(ruleId, AlertStatus.OPEN).ifPresent(alert -> {
			alert.close(Instant.now(clock));
			alert.detachRule();
			log.info("Alert {} closed: rule {} deleted", alert.getId(), ruleId);
		});
	}

}
