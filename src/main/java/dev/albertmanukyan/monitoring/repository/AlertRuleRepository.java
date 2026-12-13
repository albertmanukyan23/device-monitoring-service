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

	Optional<AlertRule> findByIdAndDeviceManagerId(Long id, Long managerId);

	Page<AlertRule> findByDeviceManagerId(Long managerId, Pageable pageable);

	Page<AlertRule> findByDeviceIdAndDeviceManagerId(Long deviceId, Long managerId, Pageable pageable);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<AlertRule> findForUpdateByIdAndDeviceManagerId(Long id, Long managerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	List<AlertRule> findForUpdateByDeviceIdAndMetricNameAndEnabledTrueOrderByIdAsc(Long deviceId, String metricName);

	boolean existsByDeviceIdAndMetricNameAndOperatorAndThreshold(Long deviceId, String metricName,
			RuleOperator operator, BigDecimal threshold);

	boolean existsByDeviceIdAndMetricNameAndOperatorAndThresholdAndIdNot(Long deviceId, String metricName,
			RuleOperator operator, BigDecimal threshold, Long id);

}
