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

package com.bytechef.component.google.calendar.trigger;

import static com.bytechef.component.definition.TriggerContext.Data.Scope.WORKFLOW;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.CALENDAR_ID;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.ID;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.RESOURCE_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.google.calendar.util.GoogleCalendarUtils.CustomEvent;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.google.commons.GoogleServices;
import com.bytechef.google.commons.GoogleUtils;
import com.google.api.client.util.DateTime;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.Calendar.Channels;
import com.google.api.services.calendar.Calendar.Channels.Stop;
import com.google.api.services.calendar.Calendar.Events;
import com.google.api.services.calendar.Calendar.Events.Watch;
import com.google.api.services.calendar.model.Channel;
import com.google.api.services.calendar.model.Event;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

/**
 * @author Monika Kušter
 */
class GoogleCalendarEventTriggerTest {

    private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");
    private static final String WEBHOOK_URL = "https://bytechef.test/webhooks/abc";
    private static final String WORKFLOW_EXECUTION_ID = "testWorkflowExecutionId";

    private final ArgumentCaptor<Channel> channelArgumentCaptor = forClass(Channel.class);
    private final Calendar mockedCalendar = mock(Calendar.class);
    private final Events mockedCalendarEvents = mock(Events.class);
    private final Channels mockedChannels = mock(Channels.class);
    private final TriggerContext.Data mockedData = mock(TriggerContext.Data.class);
    private final Events.List mockedList = mock(Events.List.class, RETURNS_SELF);
    private final Stop mockedStop = mock(Stop.class);
    private final TriggerContext mockedTriggerContext = mock(TriggerContext.class);
    private final Watch mockedWatch = mock(Watch.class);

    @BeforeEach
    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    void beforeEach() {
        when(mockedTriggerContext.data(any())).thenAnswer(
            invocation -> ((ContextFunction) invocation.getArgument(0)).apply(mockedData));
    }

    @Test
    void testWebhookEnable() throws IOException {
        UUID uuid = UUID.randomUUID();
        Parameters parameters = MockParametersFactory.create(Map.of(CALENDAR_ID, "calendar_id"));

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class);
            MockedStatic<UUID> uuidMockedStatic = mockStatic(UUID.class)) {

            uuidMockedStatic.when(UUID::randomUUID)
                .thenReturn(uuid);
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(any(Parameters.class)))
                .thenReturn(mockedCalendar);

            when(mockedCalendar.events()).thenReturn(mockedCalendarEvents);
            when(mockedCalendarEvents.watch(eq("calendar_id"), channelArgumentCaptor.capture()))
                .thenReturn(mockedWatch);
            when(mockedWatch.execute()).thenReturn(
                new Channel()
                    .setId("1234")
                    .setResourceId("resourceId")
                    .setExpiration(NOW.plus(Duration.ofDays(7))
                        .toEpochMilli()));

            WebhookEnableOutput result = GoogleCalendarEventTrigger.webhookEnable(
                parameters, parameters, WEBHOOK_URL, WORKFLOW_EXECUTION_ID, mockedTriggerContext, NOW);

            // The refresh is scheduled for the reported date: a day before the channel really expires.
            assertEquals(
                new WebhookEnableOutput(
                    Map.of(
                        ID, "1234", RESOURCE_ID, "resourceId", CALENDAR_ID, "calendar_id", "webhookUrl", WEBHOOK_URL),
                    NOW.plus(Duration.ofDays(6))),
                result);
            assertEquals(
                new Channel()
                    .setAddress(WEBHOOK_URL)
                    .setId(String.valueOf(uuid))
                    .setPayload(true)
                    .setType("web_hook"),
                channelArgumentCaptor.getValue());
        }
    }

    @Test
    void testWebhookDisable() throws IOException {
        Parameters parameters = MockParametersFactory.create(Map.of(ID, "123", RESOURCE_ID, "abc"));

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class)) {
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(any(Parameters.class)))
                .thenReturn(mockedCalendar);

            when(mockedCalendar.channels()).thenReturn(mockedChannels);
            when(mockedChannels.stop(channelArgumentCaptor.capture())).thenReturn(mockedStop);

            GoogleCalendarEventTrigger.webhookDisable(
                parameters, parameters, parameters, WORKFLOW_EXECUTION_ID, mockedTriggerContext);

            assertEquals(
                new Channel()
                    .setId("123")
                    .setResourceId("abc"),
                channelArgumentCaptor.getValue());
        }
    }

    @Test
    void testWebhookRefreshWatchesAgainAndStopsTheOldChannel() throws IOException {
        UUID uuid = UUID.randomUUID();
        Parameters connectionParameters = MockParametersFactory.create(Map.of());
        Parameters outputParameters = MockParametersFactory.create(
            Map.of(ID, "old", RESOURCE_ID, "oldResource", CALENDAR_ID, "calendar_id", "webhookUrl", WEBHOOK_URL));

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class);
            MockedStatic<UUID> uuidMockedStatic = mockStatic(UUID.class)) {

            uuidMockedStatic.when(UUID::randomUUID)
                .thenReturn(uuid);
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(any(Parameters.class)))
                .thenReturn(mockedCalendar);

            when(mockedCalendar.events()).thenReturn(mockedCalendarEvents);
            when(mockedCalendarEvents.watch(eq("calendar_id"), any(Channel.class))).thenReturn(mockedWatch);
            when(mockedWatch.execute()).thenReturn(
                new Channel()
                    .setId("new")
                    .setResourceId("newResource")
                    .setExpiration(NOW.plus(Duration.ofHours(2))
                        .toEpochMilli()));
            when(mockedCalendar.channels()).thenReturn(mockedChannels);
            when(mockedChannels.stop(channelArgumentCaptor.capture())).thenReturn(mockedStop);

            WebhookEnableOutput result = GoogleCalendarEventTrigger.webhookRefresh(
                connectionParameters, outputParameters, mockedTriggerContext, NOW);

            // A short-lived channel is renewed halfway through its life.
            assertEquals(
                new WebhookEnableOutput(
                    Map.of(
                        ID, "new", RESOURCE_ID, "newResource", CALENDAR_ID, "calendar_id", "webhookUrl", WEBHOOK_URL),
                    NOW.plus(Duration.ofHours(1))),
                result);
            assertEquals(
                new Channel()
                    .setId("old")
                    .setResourceId("oldResource"),
                channelArgumentCaptor.getValue());

            verify(mockedStop).execute();
        }
    }

    @Test
    void testWebhookRefreshFailureKeepsTheChannelAndRetriesLater() throws IOException {
        Parameters connectionParameters = MockParametersFactory.create(Map.of());
        Parameters outputParameters = MockParametersFactory.create(
            Map.of(ID, "old", RESOURCE_ID, "oldResource", CALENDAR_ID, "calendar_id", "webhookUrl", WEBHOOK_URL));

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class)) {
            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(any(Parameters.class)))
                .thenReturn(mockedCalendar);

            when(mockedCalendar.events()).thenReturn(mockedCalendarEvents);
            when(mockedCalendarEvents.watch(eq("calendar_id"), any(Channel.class))).thenReturn(mockedWatch);
            when(mockedWatch.execute()).thenThrow(new IOException("Google is down"));

            WebhookEnableOutput result = GoogleCalendarEventTrigger.webhookRefresh(
                connectionParameters, outputParameters, mockedTriggerContext, NOW);

            // The old channel stays in use, and the returned date schedules the next attempt.
            assertEquals(
                new WebhookEnableOutput(
                    Map.of(
                        ID, "old", RESOURCE_ID, "oldResource", CALENDAR_ID, "calendar_id", "webhookUrl", WEBHOOK_URL),
                    NOW.plus(Duration.ofHours(1))),
                result);

            verify(mockedCalendar, never()).channels();
        }
    }

    @Test
    void testWebhookRequestReturnsEveryChangedEventSinceTheLastCheckInUtc() throws IOException {
        Parameters parameters = MockParametersFactory.create(Map.of(CALENDAR_ID, "calendar_id"));
        Instant lastChecked = Instant.parse("2026-11-30T11:55:00Z");

        when(mockedData.fetch(WORKFLOW, "lastTimeChecked")).thenReturn(Optional.of(lastChecked.toString()));

        List<CustomEvent> result = webhookRequest(
            parameters, List.of(new Event().setId("e1"), new Event().setId("e2")));

        assertEquals(2, result.size());
        assertEquals("e1", result.get(0)
            .id());
        assertEquals("e2", result.get(1)
            .id());

        verify(mockedList).setUpdatedMin(new DateTime(lastChecked.toEpochMilli()));
        verify(mockedList).setShowDeleted(true);
        verify(mockedList).setOrderBy("updated");
        verify(mockedData).put(WORKFLOW, "lastTimeChecked", NOW.toString());
    }

    @Test
    void testWebhookRequestFollowsEveryPage() throws IOException {
        Parameters parameters = MockParametersFactory.create(Map.of(CALENDAR_ID, "calendar_id"));

        when(mockedData.fetch(WORKFLOW, "lastTimeChecked")).thenReturn(Optional.empty());

        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class);
            MockedStatic<GoogleUtils> googleUtilsMockedStatic = mockStatic(GoogleUtils.class)) {

            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(any(Parameters.class)))
                .thenReturn(mockedCalendar);
            googleUtilsMockedStatic.when(() -> GoogleUtils.getCalendarTimezone(any(Calendar.class)))
                .thenReturn("Europe/Zagreb");

            when(mockedCalendar.events()).thenReturn(mockedCalendarEvents);
            when(mockedCalendarEvents.list("calendar_id")).thenReturn(mockedList);
            when(mockedList.execute()).thenReturn(
                new com.google.api.services.calendar.model.Events()
                    .setItems(List.of(new Event().setId("e1"), new Event().setId("e2")))
                    .setNextPageToken("page2"),
                new com.google.api.services.calendar.model.Events()
                    .setItems(List.of(new Event().setId("e3"))));

            List<CustomEvent> result = GoogleCalendarEventTrigger.webhookRequest(
                parameters, parameters, mock(HttpHeaders.class), mock(HttpParameters.class), mock(WebhookBody.class),
                mock(WebhookMethod.class), mock(Parameters.class), mockedTriggerContext, NOW);

            assertEquals(
                List.of("e1", "e2", "e3"),
                result.stream()
                    .map(CustomEvent::id)
                    .toList());

            verify(mockedList).setPageToken("page2");
        }
    }

    @Test
    void testParseInstantReadsAnOlderLocalDateTimeValueInTheServerZone() {
        // Values written before the UTC change were LocalDateTime.now(ZoneId.systemDefault()).
        assertEquals(
            Instant.parse("2026-11-30T10:55:00Z"),
            GoogleCalendarEventTrigger.parseInstant("2026-11-30T11:55", ZoneId.of("Europe/Zagreb")));
        assertEquals(
            Instant.parse("2026-11-30T11:55:00Z"),
            GoogleCalendarEventTrigger.parseInstant("2026-11-30T11:55:00Z", ZoneId.of("Europe/Zagreb")));
    }

    @Test
    void testWebhookRequestWithoutHistoryStartsNow() throws IOException {
        Parameters parameters = MockParametersFactory.create(Map.of(CALENDAR_ID, "calendar_id"));

        when(mockedData.fetch(WORKFLOW, "lastTimeChecked")).thenReturn(Optional.empty());

        List<CustomEvent> result = webhookRequest(parameters, List.of());

        assertEquals(List.of(), result);

        verify(mockedList).setUpdatedMin(new DateTime(NOW.toEpochMilli()));
    }

    private List<CustomEvent> webhookRequest(Parameters parameters, List<Event> events) throws IOException {
        try (MockedStatic<GoogleServices> googleServicesMockedStatic = mockStatic(GoogleServices.class);
            MockedStatic<GoogleUtils> googleUtilsMockedStatic = mockStatic(GoogleUtils.class)) {

            googleServicesMockedStatic.when(() -> GoogleServices.getCalendar(any(Parameters.class)))
                .thenReturn(mockedCalendar);
            googleUtilsMockedStatic.when(() -> GoogleUtils.getCalendarTimezone(any(Calendar.class)))
                .thenReturn("Europe/Zagreb");

            when(mockedCalendar.events()).thenReturn(mockedCalendarEvents);
            when(mockedCalendarEvents.list("calendar_id")).thenReturn(mockedList);
            when(mockedList.execute()).thenReturn(
                new com.google.api.services.calendar.model.Events().setItems(events));

            return GoogleCalendarEventTrigger.webhookRequest(
                parameters, parameters, mock(HttpHeaders.class), mock(HttpParameters.class), mock(WebhookBody.class),
                mock(WebhookMethod.class), mock(Parameters.class), mockedTriggerContext, NOW);
        }
    }
}
