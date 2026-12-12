package dev.albertmanukyan.monitoring.enums;

public enum Severity {
	LOW,
	MEDIUM,
	HIGH,
	CRITICAL;

	// relies on declaration order, from the least to the most severe
	public boolean isAtLeast(Severity other) {
		return compareTo(other) >= 0;
	}
}
