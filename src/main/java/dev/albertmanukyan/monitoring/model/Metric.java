package dev.albertmanukyan.monitoring.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

@Entity
@Getter
@Table(name = "metrics")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Metric {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@JoinColumn(name = "device_id")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Device device;

	private String name;

	private BigDecimal value;

	private Instant measuredAt;

	@Generated
	@Column(insertable = false, updatable = false)
	private Instant createdAt;

	public Metric(Device device, String name, BigDecimal value, Instant measuredAt) {
		this.device = device;
		this.name = name;
		this.value = value;
		this.measuredAt = measuredAt;
	}

}
