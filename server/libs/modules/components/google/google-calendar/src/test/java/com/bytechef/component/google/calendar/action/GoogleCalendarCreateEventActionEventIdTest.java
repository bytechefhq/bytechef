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

import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.ALL_DAY;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.CALENDAR_ID;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.EVENT_ID;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.SUMMARY;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.USE_DEFAULT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.google.calendar.util.GoogleCalendarUtils;
import com.bytechef.component.google.calendar.util.GoogleCalendarUtils.CustomEvent;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.google.commons.GoogleServices;
import com.bytechef.google.commons.GoogleUtils;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.Calendar.Events;
import com.google.api.services.calendar.Calendar.Events.Get;
import com.google.api.services.calendar.Calendar.Events.Insert;
import com.google.api.services.calendar.model.Event;
import com.google.api.services.calendar.model.EventDateTime;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

/**
 * @author Ivica Cardic
 */
class GoogleCalendarCreateEventActionEventIdTest {

    private static final String EVENT_ID_VALUE = "lomvo0abc12";

    static {
        Objects.requireNonNull(GoogleCalendarCreateEventAction.ACTION_DEFINITION);
    }

    private final ArgumentCaptor<Event> eventArgumentCaptor = forClass(Event.class);
    private final Calendar mockedCalendar = mock(Calendar.class);
    private final Events mockedEvents = mock(Events.class);
    private final Get mockedGet = mock(Get.class);
    private final Insert mockedInsert = mock(Insert.class);
    private Parameters parameters = MockParametersFactory.create(
        Map.of(CALENDAR_ID, "calendarId", EVENT_ID, EVENT_ID_VALUE, SUMMARY, "Marko K.", ALL_DAY, false,
            USE_DEFAULT, true));

    @Test
    void testPerformSetsTheGivenEventId() throws IOException {
        when(mockedInsert.execute()).thenReturn(new Event().setId(EVENT_ID_VALUE));

        CustomEvent result = perform();

        assertEquals(EVENT_ID_VALUE, eventArgumentCaptor.getValue()
            .getId());
        assertEquals(EVENT_ID_VALUE, result.id());
    }

    @Test
    void testPerformReturnsTheExistingEventWhenTheIdIsTaken() throws IOException {
        when(mockedInsert.execute()).thenThrow(
            new GoogleJsonResponseException(
                new HttpResponseException.Builder(409, "Conflict", new HttpHeaders()), null));
        when(mockedEvents.get("calendarId", EVENT_ID_VALUE)).thenReturn(mockedGet);
        when(mockedGet.execute()).thenReturn(new Event().setId(EVENT_ID_VALUE)
            .setSummary("Marko K."));

        CustomEvent result = perform();

        assertEquals(EVENT_ID_VALUE, result.id());
        assertEquals("Marko K.", result.summary());
        verify(mockedEvents).get("calendarId", EVENT_ID_VALUE);
    }

    @Test
    void testPerformFailsOnAConflictWithoutAnEventId() throws IOException {
        parameters = MockParametersFactory.create(
            Map.of(CALENDAR_ID, "calendarId", SUMMARY, "Marko K.", ALL_DAY, false, USE_DEFAULT, true));

        when(mockedInsert.execute()).thenThrow(googleJsonResponseException(409));

        assertThrows(ProviderException.class, this::perform);
        verify(mockedEvents, never()).get(any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {
        404, 410
    })
    void testPerformFailsWhenTheEventWithTheIdCannotBeRead(int statusCode) throws IOException {
        when(mockedInsert.execute()).thenThrow(googleJsonResponseException(409));
        when(mockedEvents.get("calendarId", EVENT_ID_VALUE)).thenReturn(mockedGet);
        when(mockedGet.execute()).thenThrow(googleJsonResponseException(statusCode));

        ProviderException providerException = assertThrows(ProviderException.class, this::perform);

        assertDeletedEventException(providerException);
    }

    @Test
    void testPerformFailsWhenTheEventWithTheIdWasDeleted() throws IOException {
        when(mockedInsert.execute()).thenThrow(
            new GoogleJsonResponseException(
                new HttpResponseException.Builder(409, "Conflict", new HttpHeaders()), null));
        when(mockedEvents.get("calendarId", EVENT_ID_VALUE)).thenReturn(mockedGet);
        when(mockedGet.execute()).thenReturn(new Event().setId(EVENT_ID_VALUE)
            .setStatus("cancelled"));

        ProviderException providerException = assertThrows(ProviderException.class, this::perform);

        assertDeletedEventException(providerException);
    }

    private static void assertDeletedEventException(ProviderException providerException) {
        assertEquals(409, providerException.getStatusCode());
        assertEquals(
            "Event '" + EVENT_ID_VALUE + "' was deleted; create the event with a new id.",
            providerException.getMessage());
    }

    private static GoogleJsonResponseException googleJsonResponseException(int statusCode) {
        return new GoogleJsonResponseException(
            new HttpResponseException.Builder(statusCode, "Error", new HttpHeaders()), null);
    }

    @SuppressFBWarnings("RV_RETURN_VALUE_IGNORED_NO_SIDE_EFFECT")
    private CustomEvent perform() throws IOException {
        when(mockedCalendar.events()).thenReturn(mockedEvents);
        when(mockedEvents.insert(anyString(), eventArgumentCaptor.capture())).thenReturn(mockedInsert);
        when(mockedInsert.setSendUpdates(any())).thenReturn(mockedInsert);

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class);
            MockedStatic<GoogleCalendarUtils> googleCalendarUtilsMockedStatic = mockStatic(GoogleCalendarUtils.class);
            MockedStatic<GoogleUtils> googleUtilsMockedStatic = mockStatic(GoogleUtils.class)) {

            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(any()))
                .thenReturn(mockedCalendar);
            googleUtilsMockedStatic.when(() -> GoogleUtils.getCalendarTimezone(mockedCalendar))
                .thenReturn("Europe/Zagreb");
            googleUtilsMockedStatic.when(() -> GoogleUtils.translateGoogleIOException(any()))
                .thenAnswer(invocation -> new ProviderException(invocation.<Exception>getArgument(0)));
            googleCalendarUtilsMockedStatic.when(() -> GoogleCalendarUtils.createEventDateTime(any(), any(), any()))
                .thenReturn(new EventDateTime());
            googleCalendarUtilsMockedStatic.when(() -> GoogleCalendarUtils.createCustomEvent(any(), any()))
                .thenAnswer(invocation -> {
                    Event event = invocation.getArgument(0);

                    return new CustomEvent(
                        null, event.getId(), event.getSummary(), null, null, null, null, null, null, null, null,
                        null, List.of(), List.of(), null);
                });

            return GoogleCalendarCreateEventAction.perform(parameters, parameters, mock(ActionContext.class));
        }
    }
}
