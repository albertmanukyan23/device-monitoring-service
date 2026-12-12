package dev.albertmanukyan.monitoring.repository;

import dev.albertmanukyan.monitoring.model.Metric;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MetricRepository extends JpaRepository<Metric, Long> {

}
