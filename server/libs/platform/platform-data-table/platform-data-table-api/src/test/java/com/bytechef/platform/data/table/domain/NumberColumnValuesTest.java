/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.data.table.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
@Timeout(value = 2, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class NumberColumnValuesTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "0", "-0", "0e100", "1.5", " 1.5 ", "+1.5", "-1.5", ".5", "5.", "1e3", "1E+3", "1e-9", "0001.50", "4.9E-324",
        "0.1234567891", "1e28", "-12e27", "99999999999999999999999999999.999999999",
        "-99999999999999999999999999999.999999999", "99999999999999999999999999999.9999999994"
    })
    void testToNumberKeepsTheValueOfTextThatTheColumnHolds(String text) {
        assertThat(NumberColumnValues.toNumber(text)).isEqualByComparingTo(new BigDecimal(text.trim()));
    }

    @Test
    void testToNumberTakesTextUpToTheLongestLength() {
        assertThat(NumberColumnValues.toNumber("0." + "1".repeat(998))).isNotNull();
        assertThat(NumberColumnValues.toNumber("0." + "1".repeat(999))).isNull();
    }

    @ParameterizedTest
    @MethodSource("valuesOutOfRange")
    void testToNumberRefusesValuesThatTheColumnCannotHold(Object value) {
        assertThat(NumberColumnValues.toNumber(value)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " ", "abc", "NaN", "Infinity", "1,5", "0x10", "1e", "1 2"
    })
    void testTextThatIsNoNumberIsRefused(String text) {
        assertThat(NumberColumnValues.toNumber(text)).isNull();
        assertThat(NumberColumnValues.toLong(text)).isNull();
    }

    @Test
    void testToNumberTakesNumbersThatAreNotText() {
        assertThat(NumberColumnValues.toNumber(7)).isEqualByComparingTo("7");
        assertThat(NumberColumnValues.toNumber(Long.MAX_VALUE)).isEqualByComparingTo("9223372036854775807");
        assertThat(NumberColumnValues.toNumber(0.1)).isEqualByComparingTo("0.1");
        assertThat(NumberColumnValues.toNumber(0.1f)).isEqualByComparingTo("0.1");
        assertThat(NumberColumnValues.toNumber(Double.MIN_VALUE)).isEqualByComparingTo("4.9E-324");
        assertThat(NumberColumnValues.toNumber(BigInteger.TEN.pow(28))).isEqualByComparingTo("1e28");

        BigDecimal longDecimal = new BigDecimal("0.1000000000000000055511151231257827021181583404541015625");

        assertThat(NumberColumnValues.toNumber(longDecimal)).isEqualByComparingTo(longDecimal);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "5", " 5 ", "+5", "5.0", "0.5e1", "5000e-3", "0005"
    })
    void testToLongTakesWholeNumbers(String text) {
        assertThat(NumberColumnValues.toLong(text)).isEqualTo(5);
    }

    @Test
    void testToLongTakesTheLargestValues() {
        assertThat(NumberColumnValues.toLong("9223372036854775807")).isEqualTo(Long.MAX_VALUE);
        assertThat(NumberColumnValues.toLong("-9223372036854775808")).isEqualTo(Long.MIN_VALUE);
        assertThat(NumberColumnValues.toLong("9223372036854775808")).isNull();
        assertThat(NumberColumnValues.toLong(5.0)).isEqualTo(5);
        assertThat(NumberColumnValues.toLong(5.5)).isNull();
        assertThat(NumberColumnValues.toLong("5.5")).isNull();
    }

    @ParameterizedTest
    @MethodSource("valuesOutOfRange")
    void testToLongRefusesValuesThatTheColumnCannotHold(Object value) {
        assertThat(NumberColumnValues.toLong(value)).isNull();
    }

    @Test
    void testColumnValuesAndDatesRefuseLongText() {
        String digits = "1".repeat(1_000_000);

        assertThat(ColumnValues.isCoercible(ColumnType.NUMBER, digits)).isFalse();
        assertThat(ColumnValues.isCoercible(ColumnType.NUMBER, "1e-100000000")).isFalse();
        assertThat(ColumnValues.isCoercible(ColumnType.NUMBER, "1.5")).isTrue();
        assertThat(DateColumnValues.fromEpochMilliseconds(ColumnType.DATE, digits)).isNull();
    }

    @Test
    void testIsTooLong() {
        assertThat(NumberColumnValues.isTooLong("1".repeat(1000))).isFalse();
        assertThat(NumberColumnValues.isTooLong("1".repeat(1001))).isTrue();
        assertThat(NumberColumnValues.isTooLong(BigInteger.ONE.shiftLeft(3_000))).isFalse();
        assertThat(NumberColumnValues.isTooLong(BigInteger.ONE.shiftLeft(10_000))).isTrue();
        assertThat(NumberColumnValues.isTooLong(new BigDecimal("1e-1000000000"))).isFalse();
        assertThat(NumberColumnValues.isTooLong(1.5)).isFalse();
    }

    static Stream<Object> valuesOutOfRange() {
        return Stream.of(
            "1e-100000000", "1e-1000000000", "1e262144", "1e1000000000", "0e-100000000", "1e2147483647",
            "1e-2147483647", "1e29", "9".repeat(30), "99999999999999999999999999999.9999999995",
            "1" + "0".repeat(1_000_000), "0." + "0".repeat(1_000_000) + "1", new BigDecimal("1e-100000000"),
            new BigDecimal("1e262144"), BigInteger.TEN.pow(29), BigInteger.ONE.shiftLeft(3_000_000), 1e300, Double.NaN,
            Double.POSITIVE_INFINITY);
    }
}
