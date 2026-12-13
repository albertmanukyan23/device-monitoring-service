package dev.albertmanukyan.monitoring.model;

import dev.albertmanukyan.monitoring.enums.AlertStatus;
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
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Getter
@Table(name = "alert_instances")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AlertInstance {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@JoinColumn(name = "device_id")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Device device;

	@JoinColumn(name = "rule_id")
	@ManyToOne(fetch = FetchType.LAZY)
	@OnDelete(action = OnDeleteAction.SET_NULL)
	private AlertRule rule;

	private String metricName;

	private BigDecimal triggerValue;

	@Enumerated(EnumType.STRING)
	private Severity severity;

	@Enumerated(EnumType.STRING)
	private AlertStatus status;

	private Instant openedAt;

	private Instant closedAt;

	@Generated
	@Column(insertable = false, updatable = false)
	private Instant createdAt;

	public AlertInstance(AlertRule rule, BigDecimal triggerValue, Instant openedAt) {
		this.device = rule.getDevice();
		this.rule = rule;
		this.metricName = rule.getMetricName();
		this.triggerValue = triggerValue;
		this.severity = rule.getSeverity();
		this.status = AlertStatus.OPEN;
		this.openedAt = openedAt;
	}

	public void close(Instant closedAt) {
		this.status = AlertStatus.CLOSED;
		this.closedAt = closedAt;
	}

	// mirrors the database ON DELETE SET NULL for an alert loaded in the same transaction as the rule deletion
	public void detachRule() {
		this.rule = null;
	}

}
