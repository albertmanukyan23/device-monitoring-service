package dev.albertmanukyan.monitoring.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RuleOperatorTest {

	@ParameterizedTest(name = "{1} {0} {2} -> {3}")
	@CsvSource({
		"GREATER_THAN, 87.3, 80.0, true",
		"GREATER_THAN, 80.0, 80.0, false",
		"GREATER_THAN, 75.0, 80.0, false",
		"LESS_THAN, 9.9, 10.0, true",
		"LESS_THAN, 10.0, 10.0, false",
		"LESS_THAN, 10.1, 10.0, false",
		"EQUALS, 80.0, 80.0, true",
		"EQUALS, 80.0, 80.00, true",
		"EQUALS, 80.1, 80.0, false"
	})
	void isViolated_valueAgainstThreshold_matchesOperatorSemantics(RuleOperator operator, BigDecimal value,
			BigDecimal threshold, boolean expected) {
		assertThat(operator.isViolated(value, threshold)).isEqualTo(expected);
	}

}
