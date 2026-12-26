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

package com.bytechef.platform.data.table.execution.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bytechef.platform.data.table.execution.exception.DataTableUnknownTimeZoneException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.zone.ZoneOffsetTransition;
import java.time.zone.ZoneRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class PostgreSqlTimeZonesTest {

    private static final Instant END = Instant.parse("2100-01-01T00:00:00Z");
    private static final Instant START = Instant.parse("2000-01-01T00:00:00Z");

    @Test
    void testCurrentNamesHaveTheRulesOfTheOlderNames() {
        for (Map.Entry<String, String> entry : PostgreSqlTimeZones.CURRENT_NAMES.entrySet()) {
            ZoneRules olderRules = getRules(entry.getKey());
            ZoneRules currentRules = getRules(entry.getValue());

            assertEquals(olderRules.getOffset(START), currentRules.getOffset(START), entry::toString);
            assertEquals(getTransitions(olderRules), getTransitions(currentRules), entry::toString);
        }
    }

    @Test
    void testNoCurrentNameIsAnOlderName() {
        for (Map.Entry<String, String> entry : PostgreSqlTimeZones.CURRENT_NAMES.entrySet()) {
            assertFalse(PostgreSqlTimeZones.CURRENT_NAMES.containsKey(entry.getValue()), entry::toString);
        }
    }

    @Test
    void testGetNameReturnsCurrentNames() {
        assertEquals("Asia/Kolkata", PostgreSqlTimeZones.getName(ZoneId.of("Asia/Calcutta")));
        assertEquals("America/Los_Angeles", PostgreSqlTimeZones.getName(ZoneId.of("US/Pacific")));
        assertEquals("Europe/Brussels", PostgreSqlTimeZones.getName(ZoneId.of("CET")));
        assertEquals("Europe/Zagreb", PostgreSqlTimeZones.getName(ZoneId.of("Europe/Zagreb")));
    }

    @Test
    void testGetNameTurnsTheSignOfFixedOffsets() {
        assertEquals("-02:00", PostgreSqlTimeZones.getName(ZoneId.of("UTC+02:00")));
        assertEquals("+05:00", PostgreSqlTimeZones.getName(ZoneId.of("SystemV/EST5")));
        assertEquals("UTC", PostgreSqlTimeZones.getName(ZoneOffset.UTC));
    }

    @Test
    void testGetNameRefusesZonesOfSystemVWithSummerTime() {
        assertThrows(
            DataTableUnknownTimeZoneException.class,
            () -> PostgreSqlTimeZones.getName(ZoneId.of("SystemV/EST5EDT")));
    }

    private static ZoneRules getRules(String zone) {
        ZoneId zoneId = ZoneId.of(zone);

        return zoneId.getRules();
    }

    private static List<ZoneOffsetTransition> getTransitions(ZoneRules zoneRules) {
        List<ZoneOffsetTransition> transitions = new ArrayList<>();

        ZoneOffsetTransition transition = zoneRules.nextTransition(START);

        while (transition != null && END.isAfter(transition.getInstant())) {
            transitions.add(transition);

            transition = zoneRules.nextTransition(transition.getInstant());
        }

        return transitions;
    }
}
