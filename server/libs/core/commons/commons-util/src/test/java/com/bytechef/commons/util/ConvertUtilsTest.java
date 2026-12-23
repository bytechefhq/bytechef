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

package com.bytechef.commons.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Igor Beslic
 */
public class ConvertUtilsTest {

    @Test
    public void testConvertString() {

        for (String integerString : List.of("435", "+435", "435 ", " 435 ", "  435")) {
            Assertions.assertThat(
                ConvertUtils.convertString(integerString))
                .isInstanceOf(
                    Integer.class)
                .isEqualTo(
                    435);
        }

        for (String integerString : List.of("-125", " -125", "-125 ", " -125 ", "  -125")) {
            Assertions.assertThat(
                ConvertUtils.convertString(integerString))
                .isInstanceOf(
                    Integer.class)
                .isEqualTo(
                    -125);
        }

        Assertions.assertThat(
            ConvertUtils.convertString("452.45"))
            .isInstanceOf(
                Double.class)
            .isEqualTo(
                452.45);

        for (String booleanString : List.of("TRUE", "true", "TruE", "truE", "trUE")) {
            Assertions.assertThat(
                ConvertUtils.convertString(booleanString))
                .isInstanceOf(
                    Boolean.class)
                .isEqualTo(
                    Boolean.TRUE);
        }

        for (String booleanString : List.of("FALSE", "false", "FAlse", "FALse", "falsE")) {
            Assertions.assertThat(
                ConvertUtils.convertString(booleanString))
                .isInstanceOf(
                    Boolean.class)
                .isEqualTo(
                    Boolean.FALSE);
        }

        Assertions.assertThat(
            ConvertUtils.convertString("2011-12-03T10:15:30"))
            .isInstanceOf(
                LocalDateTime.class)
            .isEqualTo(
                LocalDateTime.of(2011, 12, 3, 10, 15, 30, 0));

        Assertions.assertThat(
            ConvertUtils.convertString("2011-12-03"))
            .isInstanceOf(
                LocalDate.class)
            .isEqualTo(
                LocalDate.of(2011, 12, 3));

        Assertions.assertThat(
            ConvertUtils.convertString("non convertable value"))
            .isInstanceOf(
                String.class)
            .isEqualTo(
                "non convertable value");

        Assertions.assertThat(
            ConvertUtils.convertString(null))
            .isNull();
    }

    @Test
    public void testConvertKnownValueRefusesUnknownProperties() {
        ConvertUtils.setObjectMapper(
            JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build());

        Assertions.assertThat(ConvertUtils.convertKnownValue(Map.of("name", "one"), Item.class))
            .isEqualTo(new Item("one"));
        Assertions.assertThat(ConvertUtils.convertValue(Map.of("nam", "one"), Item.class))
            .isEqualTo(new Item(null));
        Assertions.assertThatThrownBy(() -> ConvertUtils.convertKnownValue(Map.of("nam", "one"), Item.class))
            .isInstanceOf(UnrecognizedPropertyException.class);
    }

    @Test
    public void testConvertKnownValueRefusesValuesItWouldChange() {
        ConvertUtils.setObjectMapper(
            JsonMapper.builder()
                .build());

        for (Object count : List.of("", " ", "null", 40.7, "40.7", true)) {
            assertRefused(Map.of("count", count));
        }

        for (Object unit : List.of("", " ", "null", "3", 3)) {
            assertRefused(Map.of("unit", unit));
            assertRefused(Map.of("units", List.of(unit)));
        }
    }

    @Test
    public void testConvertKnownValueAcceptsNumbersAsTextAndTextsAsNumber() {
        ConvertUtils.setObjectMapper(
            JsonMapper.builder()
                .build());

        Assertions.assertThat(
            ConvertUtils.convertKnownValue(
                Map.of("count", "40", "name", 7, "unit", "DAYS", "units", List.of("HOURS")), Quantity.class))
            .isEqualTo(new Quantity(40L, "7", TimeUnit.DAYS, List.of(TimeUnit.HOURS)));
        Assertions.assertThat(ConvertUtils.convertKnownValue(Map.of("name", ""), Quantity.class))
            .isEqualTo(new Quantity(null, "", null, null));
    }

    private static void assertRefused(Map<String, Object> value) {
        Assertions.assertThatThrownBy(() -> ConvertUtils.convertKnownValue(value, Quantity.class))
            .as(value.toString())
            .isInstanceOf(JacksonException.class);
    }

    private record Item(String name) {
    }

    private record Quantity(Long count, String name, TimeUnit unit, List<TimeUnit> units) {
    }
}
