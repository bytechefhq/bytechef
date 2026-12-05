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

package com.bytechef.component.google.calendar.action;

import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.CALENDAR_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.google.calendar.util.GoogleCalendarUtils.SyncedEvent;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.google.commons.GoogleServices;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import com.google.api.client.util.DateTime;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.Calendar.Events;
import com.google.api.services.calendar.model.Event;
import com.google.api.services.calendar.model.EventDateTime;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/**
 * @author Ivica Cardic
 */
class GoogleCalendarListChangedEventsActionTest {

    private final ActionContext mockedActionContext = mock(ActionContext.class);
    private final Calendar mockedCalendar = mock(Calendar.class);
    private final Events mockedEvents = mock(Events.class);
    private final Events.List mockedList = mock(Events.List.class, RETURNS_SELF);

    private Map<String, Object> perform(Map<String, Object> input, Object response) throws IOException {
        Parameters parameters = MockParametersFactory.create(input);

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class)) {
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(any(Parameters.class)))
                .thenReturn(mockedCalendar);

            when(mockedCalendar.events()).thenReturn(mockedEvents);
            when(mockedEvents.list("calendar_id")).thenReturn(mockedList);

            if (response instanceof IOException ioException) {
                when(mockedList.execute()).thenThrow(ioException);
            } else {
                when(mockedList.execute()).thenReturn((com.google.api.services.calendar.model.Events) response);
            }

            return GoogleCalendarListChangedEventsAction.perform(parameters, parameters, mockedActionContext);
        }
    }

    private static Map<String, Object> input(Map<String, Object> extra) {
        Map<String, Object> input = new HashMap<>(extra);

        input.put(CALENDAR_ID, "calendar_id");

        return input;
    }

    private static Event timedEvent() {
        return new Event()
            .setId("e1")
            .setStatus("confirmed")
            .setSummary("Marko")
            .setDescription("private notes")
            .setStart(new EventDateTime().setDateTime(new DateTime("2026-12-01T09:00:00Z")))
            .setEnd(new EventDateTime().setDateTime(new DateTime("2026-12-01T10:00:00Z")))
            .setEtag("\"x\"")
            .setUpdated(new DateTime("2026-11-30T10:00:00Z"));
    }

    @Test
    void testPerformWithSyncToken() throws IOException {
        Map<String, Object> result = perform(
            input(Map.of("syncToken", "tok")),
            new com.google.api.services.calendar.model.Events()
                .setItems(List.of(timedEvent()))
                .setNextSyncToken("tok2"));

        verify(mockedList).setSyncToken("tok");
        verify(mockedList).setSingleEvents(true);
        verify(mockedList).setShowDeleted(true);
        verify(mockedList).setMaxResults(2500);
        verify(mockedList, never()).setTimeMin(any());
        verify(mockedList, never()).setOrderBy(any());

        assertEquals(
            List.of(
                new SyncedEvent(
                    "e1", "confirmed", "Marko", "2026-12-01T09:00:00Z", "2026-12-01T10:00:00Z", false, "opaque",
                    "\"x\"", "2026-11-30T10:00:00Z", null)),
            result.get("events"));
        assertEquals("tok2", result.get("nextSyncToken"));
        assertEquals(null, result.get("nextPageToken"));
        assertEquals(false, result.get("fullSyncRequired"));
    }

    @Test
    void testPerformFullSyncUsesTimeMin() throws IOException {
        perform(
            input(Map.of("syncToken", "", "timeMin", "2025-12-01T00:00:00Z")),
            new com.google.api.services.calendar.model.Events().setItems(List.of()));

        verify(mockedList).setTimeMin(new DateTime("2025-12-01T00:00:00Z"));
        verify(mockedList, never()).setSyncToken(any());
    }

    @Test
    void testPerformPassesPageToken() throws IOException {
        Map<String, Object> result = perform(
            input(Map.of("syncToken", "tok", "pageToken", "p2")),
            new com.google.api.services.calendar.model.Events()
                .setItems(List.of())
                .setNextPageToken("p3"));

        verify(mockedList).setPageToken("p2");

        assertEquals("p3", result.get("nextPageToken"));
        assertEquals(null, result.get("nextSyncToken"));
    }

    @Test
    void testPerformAllDayEvent() throws IOException {
        Event allDay = new Event()
            .setId("e2")
            .setStatus("confirmed")
            .setSummary("Holiday")
            .setTransparency("transparent")
            .setStart(new EventDateTime().setDate(new DateTime("2026-12-24")))
            .setEnd(new EventDateTime().setDate(new DateTime("2026-12-25")))
            .setEtag("\"y\"")
            .setUpdated(new DateTime("2026-11-30T10:00:00Z"))
            .setRecurringEventId("rec1");

        Map<String, Object> result = perform(
            input(Map.of("syncToken", "tok")),
            new com.google.api.services.calendar.model.Events().setItems(List.of(allDay)));

        assertEquals(
            List.of(
                new SyncedEvent(
                    "e2", "confirmed", "Holiday", "2026-12-24", "2026-12-25", true, "transparent", "\"y\"",
                    "2026-11-30T10:00:00Z", "rec1")),
            result.get("events"));
    }

    @Test
    void testPerformCancelledEventWithoutTimes() throws IOException {
        Event cancelled = new Event()
            .setId("e3")
            .setStatus("cancelled");

        Map<String, Object> result = perform(
            input(Map.of("syncToken", "tok")),
            new com.google.api.services.calendar.model.Events().setItems(List.of(cancelled)));

        assertEquals(
            List.of(new SyncedEvent("e3", "cancelled", null, null, null, false, "opaque", null, null, null)),
            result.get("events"));
    }

    @Test
    void testPerformGoneReturnsFullSyncRequired() throws IOException {
        GoogleJsonResponseException gone = new GoogleJsonResponseException(
            new HttpResponseException.Builder(410, "Gone", new HttpHeaders()), null);

        Map<String, Object> result = perform(input(Map.of("syncToken", "expired")), gone);

        assertEquals(List.of(), result.get("events"));
        assertEquals(null, result.get("nextPageToken"));
        assertEquals(null, result.get("nextSyncToken"));
        assertEquals(true, result.get("fullSyncRequired"));
    }
}
