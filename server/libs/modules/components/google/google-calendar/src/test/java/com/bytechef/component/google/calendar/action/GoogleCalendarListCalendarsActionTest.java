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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.google.commons.GoogleServices;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.Calendar.CalendarList;
import com.google.api.services.calendar.model.CalendarListEntry;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/**
 * @author Ivica Cardic
 */
class GoogleCalendarListCalendarsActionTest {

    private final ActionContext mockedActionContext = mock(ActionContext.class);
    private final Calendar mockedCalendar = mock(Calendar.class);
    private final CalendarList mockedCalendarList = mock(CalendarList.class);
    private final CalendarList.List mockedList = mock(CalendarList.List.class, RETURNS_SELF);

    @Test
    void testPerform() throws IOException {
        Parameters parameters = MockParametersFactory.create(Map.of());

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class)) {
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(any(Parameters.class)))
                .thenReturn(mockedCalendar);

            when(mockedCalendar.calendarList()).thenReturn(mockedCalendarList);
            when(mockedCalendarList.list()).thenReturn(mockedList);
            when(mockedList.execute()).thenReturn(
                new com.google.api.services.calendar.model.CalendarList()
                    .setItems(
                        List.of(
                            new CalendarListEntry()
                                .setId("ana@example.com")
                                .setSummary("Ana")
                                .setPrimary(true)
                                .setAccessRole("owner")
                                .setTimeZone("Europe/Zagreb")))
                    .setNextPageToken("p2"),
                new com.google.api.services.calendar.model.CalendarList()
                    .setItems(
                        List.of(
                            new CalendarListEntry()
                                .setId("horvat@group.calendar.google.com")
                                .setSummary("Dr. Horvat")
                                .setAccessRole("writer")
                                .setTimeZone("Europe/Zagreb"))));

            Map<String, Object> result = GoogleCalendarListCalendarsAction.perform(
                parameters, parameters, mockedActionContext);

            verify(mockedList, times(2)).setMinAccessRole("writer");
            verify(mockedList).setPageToken("p2");

            assertEquals(
                Map.of(
                    "calendars",
                    List.of(
                        Map.of(
                            "id", "ana@example.com", "summary", "Ana", "primary", true, "accessRole", "owner",
                            "timeZone", "Europe/Zagreb"),
                        Map.of(
                            "id", "horvat@group.calendar.google.com", "summary", "Dr. Horvat", "primary", false,
                            "accessRole", "writer", "timeZone", "Europe/Zagreb"))),
                result);
        }
    }
}
