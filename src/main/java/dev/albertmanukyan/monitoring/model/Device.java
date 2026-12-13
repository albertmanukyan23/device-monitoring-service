package dev.albertmanukyan.monitoring.model;

import dev.albertmanukyan.monitoring.enums.DeviceStatus;
import dev.albertmanukyan.monitoring.enums.DeviceType;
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
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CurrentTimestamp;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Getter
@Table(name = "devices")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Device {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Setter
	private String name;

	@Setter
	@Enumerated(EnumType.STRING)
	private DeviceType type;

	@Setter
	private String location;

	@Setter
	@JdbcTypeCode(SqlTypes.JSON)
	private Map<String, String> attributes = new HashMap<>();

	@Enumerated(EnumType.STRING)
	private DeviceStatus status;

	private String apiKeyHash;

	@JoinColumn(name = "manager_id")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private User manager;

	@Generated
	@Column(insertable = false, updatable = false)
	private Instant createdAt;

	@CurrentTimestamp
	private Instant updatedAt;

	public Device(String name, DeviceType type, String location, Map<String, String> attributes, User manager) {
		this.name = name;
		this.type = type;
		this.location = location;
		this.attributes = new HashMap<>(attributes);
		this.status = DeviceStatus.ACTIVE;
		this.manager = manager;
	}

	// also the entry point for a future key rotation: the new hash simply replaces the old one
	public void issueApiKey(String apiKeyHash) {
		this.apiKeyHash = apiKeyHash;
	}

	public void activate() {
		status = DeviceStatus.ACTIVE;
	}

	public void deactivate() {
		status = DeviceStatus.INACTIVE;
	}

}
