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
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.EVENT_ID;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.google.commons.GoogleServices;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.Calendar.Calendars;
import com.google.api.services.calendar.Calendar.Events;
import com.google.api.services.calendar.Calendar.Events.Delete;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

/**
 * @author Monika Kušter
 */
class GoogleCalendarDeleteEventActionTest {

    private final Calendar mockedCalendar = mock(Calendar.class);
    private final Events mockedEvents = mock(Events.class);
    private final Calendars mockedCalendars = mock(Calendars.class);
    private final Calendars.Get mockedCalendarsGet = mock(Calendars.Get.class);
    private final Delete mockedDelete = mock(Delete.class);
    private final Parameters parameters = MockParametersFactory.create(
        Map.of(CALENDAR_ID, "calendarId", EVENT_ID, "id"));
    private final ArgumentCaptor<Parameters> parametersArgumentCaptor = forClass(Parameters.class);
    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);

    @Test
    void testPerform() throws IOException {
        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class)) {

            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(parametersArgumentCaptor.capture()))
                .thenReturn(mockedCalendar);

            when(mockedCalendar.events())
                .thenReturn(mockedEvents);
            when(mockedEvents.delete(stringArgumentCaptor.capture(), stringArgumentCaptor.capture()))
                .thenReturn(mockedDelete);

            Object result = GoogleCalendarDeleteEventAction.perform(parameters, parameters, mock(ActionContext.class));

            assertNull(result);
            assertEquals(parameters, parametersArgumentCaptor.getValue());
            assertEquals(List.of("calendarId", "id"), stringArgumentCaptor.getAllValues());

            verify(mockedDelete, times(1)).execute();
        }
    }

    @Test
    void testPerformTreatsAGoneEventAsDeleted() throws IOException {
        stubDeleteFailure(410);

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class)) {
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(parameters))
                .thenReturn(mockedCalendar);

            assertDoesNotThrow(
                () -> GoogleCalendarDeleteEventAction.perform(parameters, parameters, mock(ActionContext.class)));
        }

        verify(mockedCalendar, never()).calendars();
    }

    @Test
    void testPerformTreatsAMissingEventInAnExistingCalendarAsDeleted() throws IOException {
        stubDeleteFailure(404);
        stubCalendarGet();

        when(mockedCalendarsGet.execute()).thenReturn(new com.google.api.services.calendar.model.Calendar());

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class)) {
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(parameters))
                .thenReturn(mockedCalendar);

            assertDoesNotThrow(
                () -> GoogleCalendarDeleteEventAction.perform(parameters, parameters, mock(ActionContext.class)));
        }
    }

    @Test
    void testPerformFailsWhenTheCalendarCannotBeFound() throws IOException {
        stubDeleteFailure(404);
        stubCalendarGet();

        when(mockedCalendarsGet.execute()).thenThrow(
            new GoogleJsonResponseException(new HttpResponseException.Builder(404, "Error", new HttpHeaders()), null));

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class)) {
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(parameters))
                .thenReturn(mockedCalendar);

            ProviderException providerException = assertThrows(
                ProviderException.class,
                () -> GoogleCalendarDeleteEventAction.perform(parameters, parameters, mock(ActionContext.class)));

            assertEquals(404, providerException.getStatusCode());
        }
    }

    @Test
    void testPerformFailsOnOtherErrors() throws IOException {
        stubDeleteFailure(500);

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class)) {
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(parameters))
                .thenReturn(mockedCalendar);

            assertThrows(
                ProviderException.class,
                () -> GoogleCalendarDeleteEventAction.perform(parameters, parameters, mock(ActionContext.class)));
        }
    }

    private void stubCalendarGet() throws IOException {
        when(mockedCalendar.calendars())
            .thenReturn(mockedCalendars);
        when(mockedCalendars.get("calendarId"))
            .thenReturn(mockedCalendarsGet);
    }

    private void stubDeleteFailure(int statusCode) throws IOException {
        when(mockedCalendar.events())
            .thenReturn(mockedEvents);
        when(mockedEvents.delete("calendarId", "id"))
            .thenReturn(mockedDelete);
        when(mockedDelete.execute())
            .thenThrow(
                new GoogleJsonResponseException(
                    new HttpResponseException.Builder(statusCode, "Error", new HttpHeaders()), null));
    }
}
