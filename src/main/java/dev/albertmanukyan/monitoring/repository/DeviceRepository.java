package dev.albertmanukyan.monitoring.repository;

import dev.albertmanukyan.monitoring.model.Device;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

// operator queries filter by manager in the same statement, so a foreign device is simply not found
public interface DeviceRepository extends JpaRepository<Device, Long> {

	// loads managers in the same query, so a page of devices never triggers one query per manager
	@EntityGraph(attributePaths = "manager")
	Page<Device> findByManagerId(Long managerId, Pageable pageable);

	Optional<Device> findByIdAndManagerId(Long id, Long managerId);

	Optional<Device> findByApiKeyHash(String apiKeyHash);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Device> findForUpdateByIdAndManagerId(Long id, Long managerId);

	@Lock(LockModeType.PESSIMISTIC_READ)
	Optional<Device> findForShareById(Long id);

}
