package dev.albertmanukyan.monitoring.repository;

import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AlertInstanceRepository extends JpaRepository<AlertInstance, Long>,
		JpaSpecificationExecutor<AlertInstance> {

	Optional<AlertInstance> findByIdAndDeviceManagerId(Long id, Long managerId);

	List<AlertInstance> findByRuleIdInAndStatus(Collection<Long> ruleIds, AlertStatus status);

	Optional<AlertInstance> findByRuleIdAndStatus(Long ruleId, AlertStatus status);

	List<AlertInstance> findByDeviceIdAndStatus(Long deviceId, AlertStatus status);

}
