package dev.albertmanukyan.monitoring.repository.specification;

import dev.albertmanukyan.monitoring.enums.AlertStatus;
import dev.albertmanukyan.monitoring.enums.Severity;
import dev.albertmanukyan.monitoring.model.AlertInstance;
import org.springframework.data.jpa.domain.Specification;

public final class AlertInstanceSpecifications {

	private static final String DEVICE = "device";
	private static final String ID = "id";
	private static final String MANAGER = "manager";
	private static final String STATUS = "status";
	private static final String SEVERITY = "severity";

	private AlertInstanceSpecifications() {
	}

	public static Specification<AlertInstance> ownedBy(Long managerId) {
		return (root, query, builder) -> builder.equal(root.get(DEVICE).get(MANAGER).get(ID), managerId);
	}

	public static Specification<AlertInstance> hasDevice(Long deviceId) {
		return (root, query, builder) -> builder.equal(root.get(DEVICE).get(ID), deviceId);
	}

	public static Specification<AlertInstance> hasStatus(AlertStatus status) {
		return (root, query, builder) -> builder.equal(root.get(STATUS), status);
	}

	public static Specification<AlertInstance> hasSeverity(Severity severity) {
		return (root, query, builder) -> builder.equal(root.get(SEVERITY), severity);
	}

}
