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

import java.sql.Date;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class DateColumnValuesTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "2026-01-31", "2026-1-31", " 2026-01-31 ", "2026-01-31 08:00", "2026-01-31T23:30:00Z",
        "2026-02-01T01:00:00+02:00"
    })
    void testToDate(String value) {
        assertThat(DateColumnValues.toDate(value)).isEqualTo(Date.valueOf("2026-01-31"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "2026-01-31 08:00", "2026-01-31 08:00:00", "2026-01-31T08:00:00", "2026-01-31T08:00:00Z",
        "2026-01-31T10:00:00+02:00"
    })
    void testToTimestamp(String value) {
        assertThat(DateColumnValues.toTimestamp(value)).isEqualTo(LocalDateTime.of(2026, 1, 31, 8, 0));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "2026-02-30", "2026-2-30", "2026-02-30 08:00", "2026-02-30T08:00:00Z", "tomorrow"
    })
    void testDatesThatDoNotExistAreRefused(String value) {
        assertThat(DateColumnValues.toDate(value)).isNull();
        assertThat(DateColumnValues.toTimestamp(value)).isNull();
    }

    @Test
    void testFromEpochMilliseconds() {
        assertThat(DateColumnValues.isEpochLike("1769846400000")).isTrue();
        assertThat(DateColumnValues.isEpochLike("2026-01-31")).isFalse();
        assertThat(DateColumnValues.fromEpochMilliseconds(ColumnType.DATE, 1769846400000L))
            .isEqualTo(Date.valueOf("2026-01-31"));
        assertThat(DateColumnValues.fromEpochMilliseconds(ColumnType.DATE_TIME, "1769846400000"))
            .isEqualTo(LocalDateTime.of(2026, 1, 31, 8, 0));
        assertThat(DateColumnValues.fromEpochMilliseconds(ColumnType.DATE, 12345)).isNull();
        assertThat(DateColumnValues.fromEpochMilliseconds(ColumnType.DATE, true)).isNull();
    }
}
