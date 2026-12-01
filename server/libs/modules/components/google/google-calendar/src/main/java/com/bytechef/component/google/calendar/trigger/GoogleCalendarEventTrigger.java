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

import static com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.definition.TriggerContext.Data.Scope.WORKFLOW;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.CALENDAR_ID;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.EVENT_OUTPUT_PROPERTY;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.ID;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.RESOURCE_ID;
import static com.bytechef.component.google.calendar.util.GoogleCalendarUtils.createCustomEvent;
import static com.bytechef.google.commons.GoogleUtils.translateGoogleIOException;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.OptionsFunction;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.google.calendar.util.GoogleCalendarUtils;
import com.bytechef.component.google.calendar.util.GoogleCalendarUtils.CustomEvent;
import com.bytechef.google.commons.GoogleServices;
import com.bytechef.google.commons.GoogleUtils;
import com.google.api.client.util.DateTime;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.model.Channel;
import com.google.api.services.calendar.model.Event;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Fires once per changed event (a non-batch trigger returning a list fans out to one execution per item), so a
 * notification covering several changes loses none of them. The "changed since" window is kept in UTC instants. Google
 * watch channels expire (about a week by default), so the channel's expiration is reported and the trigger renews it
 * before then; the calendar id and webhook URL are kept in the enable output for that.
 *
 * @author Monika Kušter
 */
public class GoogleCalendarEventTrigger {

    static final String LAST_TIME_CHECKED = "lastTimeChecked";
    static final String WEBHOOK_URL = "webhookUrl";

    private static final Duration EDITOR_LOOKBACK = Duration.ofHours(3);

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newOrUpdatedEvent")
        .title("New or Updated Event")
        .description("Triggers when an event is added or updated.")
        .help(
            "", "https://docs.bytechef.io/reference/components/google-calendar_v1#new-or-updated-event")
        .type(TriggerType.DYNAMIC_WEBHOOK)
        .properties(
            string(CALENDAR_ID)
                .label("Calendar ID")
                .description("Unique identifier of the calendar.")
                .options((OptionsFunction<String>) GoogleCalendarUtils::getCalendarIdOptions)
                .required(true))
        .output(outputSchema(EVENT_OUTPUT_PROPERTY))
        .webhookEnable(GoogleCalendarEventTrigger::webhookEnable)
        .webhookDisable(GoogleCalendarEventTrigger::webhookDisable)
        .dynamicWebhookRefresh(GoogleCalendarEventTrigger::webhookRefresh)
        .webhookRequest(GoogleCalendarEventTrigger::webhookRequest);

    private GoogleCalendarEventTrigger() {
    }

    protected static WebhookEnableOutput webhookEnable(
        Parameters inputParameters, Parameters connectionParameters, String webhookUrl, String workflowExecutionId,
        TriggerContext context) {

        return watch(
            GoogleServices.getCalendar(connectionParameters), inputParameters.getRequiredString(CALENDAR_ID),
            webhookUrl);
    }

    protected static void webhookDisable(
        Parameters inputParameters, Parameters connectionParameters, Parameters outputParameters,
        String workflowExecutionId, TriggerContext context) {

        stop(GoogleServices.getCalendar(connectionParameters), outputParameters);
    }

    /**
     * A Google channel cannot be extended: open a new one for the same calendar and address, then stop the old one.
     * Stopping is best-effort — the old channel expires on its own anyway.
     */
    protected static WebhookEnableOutput webhookRefresh(
        Parameters connectionParameters, Parameters outputParameters, TriggerContext context) {

        Calendar calendar = GoogleServices.getCalendar(connectionParameters);

        WebhookEnableOutput webhookEnableOutput = watch(
            calendar, outputParameters.getRequiredString(CALENDAR_ID), outputParameters.getRequiredString(WEBHOOK_URL));

        try {
            stop(calendar, outputParameters);
        } catch (ProviderException e) {
            context.log(log -> log.warn("Could not stop the previous Google Calendar channel", e));
        }

        return webhookEnableOutput;
    }

    protected static List<CustomEvent> webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters output, TriggerContext context) {

        return webhookRequest(
            inputParameters, connectionParameters, headers, parameters, body, method, output, context, Instant.now());
    }

    static List<CustomEvent> webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters output, TriggerContext context, Instant now) {

        Optional<Object> lastTimeCheckedOptional = context.data(data -> data.fetch(WORKFLOW, LAST_TIME_CHECKED));

        Instant since = lastTimeCheckedOptional.map(value -> parseInstant(value.toString(), ZoneId.systemDefault()))
            .orElse(context.isEditorEnvironment() ? now.minus(EDITOR_LOOKBACK) : now);

        Calendar calendar = GoogleServices.getCalendar(connectionParameters);

        String calendarTimezone = GoogleUtils.getCalendarTimezone(calendar);

        List<Event> events = new ArrayList<>();

        try {
            Calendar.Events.List request = calendar.events()
                .list(inputParameters.getRequiredString(CALENDAR_ID))
                .setOrderBy("updated")
                .setShowDeleted(true)
                .setUpdatedMin(new DateTime(since.toEpochMilli()));

            String pageToken = null;

            do {
                com.google.api.services.calendar.model.Events page = request.setPageToken(pageToken)
                    .execute();

                if (page.getItems() != null) {
                    events.addAll(page.getItems());
                }

                pageToken = page.getNextPageToken();
            } while (pageToken != null);
        } catch (IOException e) {
            throw translateGoogleIOException(e);
        }

        context.data(data -> data.put(WORKFLOW, LAST_TIME_CHECKED, now.toString()));

        return events.stream()
            .map(event -> createCustomEvent(event, calendarTimezone))
            .toList();
    }

    /**
     * Reads the stored window start. It is written as a UTC instant; values written before that change are
     * LocalDateTime strings in the server's zone ({@code legacyZone}).
     */
    static Instant parseInstant(String value, ZoneId legacyZone) {
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            return LocalDateTime.parse(value)
                .atZone(legacyZone)
                .toInstant();
        }
    }

    private static WebhookEnableOutput watch(Calendar calendar, String calendarId, String webhookUrl) {
        Channel channelConfig = new Channel()
            .setAddress(webhookUrl)
            .setId(String.valueOf(UUID.randomUUID()))
            .setPayload(true)
            .setType("web_hook");

        Channel channel;

        try {
            channel = calendar.events()
                .watch(calendarId, channelConfig)
                .execute();
        } catch (IOException e) {
            throw translateGoogleIOException(e);
        }

        Instant expiration = channel.getExpiration() == null ? null : Instant.ofEpochMilli(channel.getExpiration());

        return new WebhookEnableOutput(
            Map.of(
                ID, channel.getId(), RESOURCE_ID, channel.getResourceId(), CALENDAR_ID, calendarId, WEBHOOK_URL,
                webhookUrl),
            expiration);
    }

    private static void stop(Calendar calendar, Parameters outputParameters) {
        Channel channel = new Channel()
            .setId(outputParameters.getRequiredString(ID))
            .setResourceId(outputParameters.getRequiredString(RESOURCE_ID));

        try {
            calendar.channels()
                .stop(channel)
                .execute();
        } catch (IOException e) {
            throw new ProviderException(e);
        }
    }
}
