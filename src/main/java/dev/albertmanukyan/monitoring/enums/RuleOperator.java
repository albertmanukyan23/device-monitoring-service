package dev.albertmanukyan.monitoring.enums;

import java.math.BigDecimal;

public enum RuleOperator {
	GREATER_THAN,
	LESS_THAN,
	EQUALS;

	// compareTo, not equals: BigDecimal.equals treats 80.0 and 80.00 as different values
	public boolean isViolated(BigDecimal value, BigDecimal threshold) {
		int comparison = value.compareTo(threshold);
		return switch (this) {
			case GREATER_THAN -> comparison > 0;
			case LESS_THAN -> comparison < 0;
			case EQUALS -> comparison == 0;
		};
	}
}
