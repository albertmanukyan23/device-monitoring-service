package dev.albertmanukyan.monitoring.model;

import dev.albertmanukyan.monitoring.enums.RuleOperator;
import dev.albertmanukyan.monitoring.enums.Severity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;

@Entity
@Getter
@Table(name = "alert_rules")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AlertRule {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@JoinColumn(name = "device_id")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Device device;

	private String metricName;

	@Setter
	@Enumerated(EnumType.STRING)
	private RuleOperator operator;

	@Setter
	private BigDecimal threshold;

	@Setter
	@Enumerated(EnumType.STRING)
	private Severity severity;

	@Setter
	private boolean enabled = true;

	private Instant lastEvaluatedAt;

	@Generated
	@Column(insertable = false, updatable = false)
	private Instant createdAt;

	public AlertRule(Device device, String metricName, RuleOperator operator, BigDecimal threshold, Severity severity) {
		this.device = device;
		this.metricName = metricName;
		this.operator = operator;
		this.threshold = threshold;
		this.severity = severity;
	}

	public boolean isViolatedBy(BigDecimal value) {
		return operator.isViolated(value, threshold);
	}

	// a reading measured before the last evaluated one arrived late and must not change the alert state
	public boolean isStale(Instant measuredAt) {
		return lastEvaluatedAt != null && measuredAt.isBefore(lastEvaluatedAt);
	}

	public void markEvaluated(Instant measuredAt) {
		lastEvaluatedAt = measuredAt;
	}

}
