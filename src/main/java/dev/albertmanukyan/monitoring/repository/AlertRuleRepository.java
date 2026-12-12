package dev.albertmanukyan.monitoring.repository;

import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.model.AlertRule;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface AlertRuleRepository extends JpaRepository<AlertRule, Long> {

	// operator queries filter by the device manager in the same statement, so a foreign rule is simply not found
	Optional<AlertRule> findByIdAndDeviceManagerId(Long id, Long managerId);

	Page<AlertRule> findByDeviceManagerId(Long managerId, Pageable pageable);

	Page<AlertRule> findByDeviceIdAndDeviceManagerId(Long deviceId, Long managerId, Pageable pageable);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<AlertRule> findForUpdateById(Long id);

	// ordered by id so concurrent evaluations lock the same rows in the same order and cannot deadlock
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	List<AlertRule> findByDeviceIdAndMetricNameAndEnabledTrueOrderByIdAsc(Long deviceId, String metricName);

	boolean existsByDeviceIdAndMetricNameAndOperatorAndThreshold(Long deviceId, String metricName,
			RuleOperator operator, BigDecimal threshold);

	boolean existsByDeviceIdAndMetricNameAndOperatorAndThresholdAndIdNot(Long deviceId, String metricName,
			RuleOperator operator, BigDecimal threshold, Long id);

}
