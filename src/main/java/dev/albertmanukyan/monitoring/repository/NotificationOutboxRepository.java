package dev.albertmanukyan.monitoring.repository;

import dev.albertmanukyan.monitoring.model.NotificationOutbox;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, Long> {

	// SKIP LOCKED lets several dispatcher instances share the work without ever claiming the same row
	@Query(value = """
			select * from notification_outbox
			where (status = 'PENDING' and next_attempt_at <= :now)
			or (status = 'PROCESSING' and locked_until < :now)
			order by id
			limit :limit
			for update skip locked
			""", nativeQuery = true)
	List<NotificationOutbox> findDueForUpdate(Instant now, int limit);

}
