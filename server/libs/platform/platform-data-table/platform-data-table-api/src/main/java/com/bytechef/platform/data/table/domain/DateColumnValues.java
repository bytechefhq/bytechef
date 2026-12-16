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

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalQuery;
import java.util.Date;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class DateColumnValues {

    private static final Pattern EPOCH_PATTERN = Pattern.compile("-?\\d+");

    private static final long MIN_EPOCH_MILLISECONDS = 100_000_000_000L;

    private static final DateTimeFormatter[] STRICT_DATE_FORMATTERS = {
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("uuuu-M-d")
            .withResolverStyle(ResolverStyle.STRICT)
    };

    private static final DateTimeFormatter[] STRICT_DATE_TIME_FORMATTERS = {
        DateTimeFormatter.ISO_DATE_TIME,
        DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT),
        DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
            .withResolverStyle(ResolverStyle.STRICT)
    };

    private DateColumnValues() {
    }

    public static @Nullable Object fromEpochMilliseconds(ColumnType columnType, Object rawValue) {
        if (rawValue instanceof Boolean) {
            return null;
        }

        Long epochMilliseconds = toLong(rawValue);

        if (epochMilliseconds == null || Math.abs(epochMilliseconds) < MIN_EPOCH_MILLISECONDS) {
            return null;
        }

        LocalDateTime dateTime;

        try {
            dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMilliseconds), ZoneOffset.UTC);
        } catch (DateTimeException dateTimeException) {
            return null;
        }

        return columnType == ColumnType.DATE ? java.sql.Date.valueOf(dateTime.toLocalDate()) : dateTime;
    }

    private static Instant toInstant(Date date) {
        if (date instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }

        return Instant.ofEpochMilli(date.getTime());
    }

    public static @Nullable Object toDate(Object rawValue) {
        if (rawValue instanceof java.sql.Date sqlDate) {
            return sqlDate;
        }

        if (rawValue instanceof Date date) {
            return java.sql.Date.valueOf(LocalDate.ofInstant(toInstant(date), ZoneOffset.UTC));
        }

        String value = String.valueOf(rawValue)
            .trim();

        for (DateTimeFormatter dateTimeFormatter : STRICT_DATE_FORMATTERS) {
            LocalDate localDate = parseOrNull(value, dateTimeFormatter, LocalDate::from);

            if (localDate != null) {
                return java.sql.Date.valueOf(localDate);
            }
        }

        TemporalAccessor dateTime = parseDateTimeStrictly(value);

        if (dateTime == null) {
            return null;
        }

        if (dateTime.query(TemporalQueries.zone()) != null) {
            return java.sql.Date.valueOf(LocalDate.ofInstant(Instant.from(dateTime), ZoneOffset.UTC));
        }

        return java.sql.Date.valueOf(LocalDate.from(dateTime));
    }

    public static @Nullable Object toTimestamp(Object rawValue) {
        if (rawValue instanceof Date date) {
            return LocalDateTime.ofInstant(toInstant(date), ZoneOffset.UTC);
        }

        TemporalAccessor dateTime = parseDateTimeStrictly(
            String.valueOf(rawValue)
                .trim());

        if (dateTime == null) {
            return null;
        }

        if (dateTime.query(TemporalQueries.zone()) != null) {
            return LocalDateTime.ofInstant(Instant.from(dateTime), ZoneOffset.UTC);
        }

        return LocalDateTime.from(dateTime);
    }

    private static @Nullable TemporalAccessor parseDateTimeStrictly(String value) {
        for (DateTimeFormatter dateTimeFormatter : STRICT_DATE_TIME_FORMATTERS) {
            TemporalAccessor dateTime = parseOrNull(value, dateTimeFormatter, temporalAccessor -> temporalAccessor);

            if (dateTime != null) {
                return dateTime;
            }
        }

        return null;
    }

    private static <T> @Nullable T parseOrNull(String value, DateTimeFormatter formatter, TemporalQuery<T> query) {
        try {
            return formatter.parse(value, query);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    public static boolean isEpochLike(Object rawValue) {
        if (rawValue instanceof Number || rawValue instanceof Boolean) {
            return true;
        }

        if (rawValue instanceof CharSequence charSequence) {
            String value = String.valueOf(charSequence);

            return EPOCH_PATTERN.matcher(value.trim())
                .matches();
        }

        return false;
    }

    private static @Nullable Long toLong(Object rawValue) {
        try {
            String text = String.valueOf(rawValue);

            BigDecimal decimal = new BigDecimal(text.trim());

            return decimal.longValueExact();
        } catch (ArithmeticException | NumberFormatException exception) {
            return null;
        }
    }
}
