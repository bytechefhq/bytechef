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

package com.bytechef.component.google.calendar.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.google.calendar.util.GoogleCalendarUtils.CustomEvent;
import com.google.api.client.util.DateTime;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.model.Event;
import com.google.api.services.calendar.model.EventDateTime;
import com.google.api.services.calendar.model.Events;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class GoogleCalendarUtilsBusyEventsTest {

    private static final String CALENDAR_ID = "calendarId";
    private static final String TIMEZONE = "Europe/Zagreb";

    private final Calendar mockedCalendar = mock(Calendar.class);
    private final Calendar.Events mockedEvents = mock(Calendar.Events.class);
    private final Calendar.Events.List mockedEventsList = mock(Calendar.Events.List.class);

    @BeforeEach
    void beforeEach() throws IOException {
        when(mockedCalendar.events()).thenReturn(mockedEvents);
        when(mockedEvents.list(CALENDAR_ID)).thenReturn(mockedEventsList);
        when(mockedEventsList.setSingleEvents(anyBoolean())).thenReturn(mockedEventsList);
        when(mockedEventsList.setShowDeleted(anyBoolean())).thenReturn(mockedEventsList);
        when(mockedEventsList.setOrderBy(anyString())).thenReturn(mockedEventsList);
        when(mockedEventsList.setTimeMin(any())).thenReturn(mockedEventsList);
        when(mockedEventsList.setTimeMax(any())).thenReturn(mockedEventsList);
        when(mockedEventsList.setPageToken(any())).thenReturn(mockedEventsList);
    }

    @Test
    void testGetBusyEventsReadsEveryPageAndSkipsFreeAndCancelledEvents() throws IOException {
        when(mockedEventsList.execute()).thenReturn(
            new Events()
                .setItems(List.of(timed("a", "09:00", "10:00", null, null)))
                .setNextPageToken("p2"),
            new Events()
                .setItems(List.of(
                    timed("b", "11:00", "12:00", "transparent", null),
                    timed("c", "13:00", "14:00", null, "cancelled"),
                    timed("moved", "15:00", "16:00", "opaque", "confirmed"))));

        List<CustomEvent> busyEvents = GoogleCalendarUtils.getBusyEvents(
            mockedCalendar, CALENDAR_ID, at(8), at(20), TIMEZONE, List.of());

        assertEquals(List.of("a", "moved"), busyEvents.stream()
            .map(CustomEvent::id)
            .toList());
        assertEquals(at(9), busyEvents.getFirst()
            .startTime());
        verify(mockedEventsList).setPageToken("p2");
    }

    @Test
    void testGetBusyEventsAsksForSingleNotDeletedEventsInTheWindow() throws IOException {
        when(mockedEventsList.execute()).thenReturn(new Events());

        GoogleCalendarUtils.getBusyEvents(mockedCalendar, CALENDAR_ID, at(8), at(20), TIMEZONE, List.of());

        verify(mockedEventsList).setSingleEvents(true);
        verify(mockedEventsList).setShowDeleted(false);
        verify(mockedEventsList).setTimeMin(sameInstant("2026-12-07T08:00:00+01:00"));
        verify(mockedEventsList).setTimeMax(sameInstant("2026-12-07T20:00:00+01:00"));
    }

    private static DateTime sameInstant(String rfc3339) {
        long expected = DateTime.parseRfc3339(rfc3339)
            .getValue();

        return argThat(dateTime -> dateTime != null && dateTime.getValue() == expected);
    }

    @Test
    void testGetBusyEventsLeavesOutExcludedEvents() throws IOException {
        when(mockedEventsList.execute()).thenReturn(
            new Events().setItems(List.of(
                timed("a", "09:00", "10:00", null, null),
                timed("moved", "15:00", "16:00", null, null))));

        List<CustomEvent> busyEvents = GoogleCalendarUtils.getBusyEvents(
            mockedCalendar, CALENDAR_ID, at(8), at(20), TIMEZONE, List.of("moved"));

        assertEquals(List.of("a"), busyEvents.stream()
            .map(CustomEvent::id)
            .toList());
    }

    @Test
    void testGetBusyEventsLeavesOutEveryOccurrenceOfAnExcludedRecurringEvent() throws IOException {
        when(mockedEventsList.execute()).thenReturn(
            new Events().setItems(List.of(
                timed("a", "09:00", "10:00", null, null),
                timed("weekly_20261207T100000Z", "11:00", "12:00", null, null).setRecurringEventId("weekly"))));

        List<CustomEvent> busyEvents = GoogleCalendarUtils.getBusyEvents(
            mockedCalendar, CALENDAR_ID, at(8), at(20), TIMEZONE, List.of("weekly"));

        assertEquals(List.of("a"), busyEvents.stream()
            .map(CustomEvent::id)
            .toList());
    }

    @Test
    void testGetBusyEventsKeepsOpaqueAllDayEventsAndSkipsTransparentOnes() throws IOException {
        when(mockedEventsList.execute()).thenReturn(
            new Events().setItems(List.of(
                allDay("holiday", "2026-12-07", "2026-12-08", "opaque"),
                allDay("birthday", "2026-12-08", "2026-12-09", "transparent"))));

        List<CustomEvent> busyEvents = GoogleCalendarUtils.getBusyEvents(
            mockedCalendar, CALENDAR_ID, LocalDateTime.of(2026, 12, 7, 0, 0), LocalDateTime.of(2026, 12, 9, 0, 0),
            TIMEZONE, List.of());

        assertEquals(List.of("holiday"), busyEvents.stream()
            .map(CustomEvent::id)
            .toList());
        assertEquals(LocalDate.of(2026, 12, 7), busyEvents.getFirst()
            .startTime());
    }

    @Test
    void testGetBusyEventsKeepsEventsThatTouchOrFillTheWindow() throws IOException {
        when(mockedEventsList.execute()).thenReturn(
            new Events().setItems(List.of(
                timed("exact", "09:00", "10:00", null, null),
                timed("longer", "09:00", "13:00", null, null),
                timed("before", "08:00", "10:00", null, null))));

        List<CustomEvent> busyEvents = GoogleCalendarUtils.getBusyEvents(
            mockedCalendar, CALENDAR_ID, at(9), at(10), TIMEZONE, List.of());

        assertEquals(List.of("exact", "longer", "before"), busyEvents.stream()
            .map(CustomEvent::id)
            .toList());
    }

    @Test
    void testGetBusyEventsLeavesOutEventsThatOnlyTouchTheWindow() throws IOException {
        when(mockedEventsList.execute()).thenReturn(
            new Events().setItems(List.of(
                timed("endsAtFrom", "08:00", "09:00", null, null),
                timed("startsAtTo", "10:00", "11:00", null, null),
                timed("inside", "09:15", "09:45", null, null),
                allDay("dayBefore", "2026-12-06", "2026-12-07", "opaque"))));

        List<CustomEvent> busyEvents = GoogleCalendarUtils.getBusyEvents(
            mockedCalendar, CALENDAR_ID, at(0), at(10), TIMEZONE, List.of());

        assertEquals(List.of("endsAtFrom", "inside"), busyEvents.stream()
            .map(CustomEvent::id)
            .toList());

        busyEvents = GoogleCalendarUtils.getBusyEvents(
            mockedCalendar, CALENDAR_ID, at(9), at(10), TIMEZONE, List.of());

        assertEquals(List.of("inside"), busyEvents.stream()
            .map(CustomEvent::id)
            .toList());
    }

    private static LocalDateTime at(int hour) {
        return LocalDateTime.of(2026, 12, 7, hour, 0);
    }

    private static Event timed(String id, String start, String end, String transparency, String status) {
        return new Event()
            .setId(id)
            .setStart(new EventDateTime().setDateTime(new DateTime("2026-12-07T" + start + ":00+01:00")))
            .setEnd(new EventDateTime().setDateTime(new DateTime("2026-12-07T" + end + ":00+01:00")))
            .setTransparency(transparency)
            .setStatus(status);
    }

    private static Event allDay(String id, String start, String end, String transparency) {
        return new Event()
            .setId(id)
            .setStart(new EventDateTime().setDate(new DateTime(start)))
            .setEnd(new EventDateTime().setDate(new DateTime(end)))
            .setTransparency(transparency);
    }
}
