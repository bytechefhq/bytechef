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

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.CALENDAR_ID;
import static com.bytechef.component.google.calendar.constant.GoogleCalendarConstants.CALENDAR_ID_PROPERTY;
import static com.bytechef.google.commons.GoogleUtils.translateGoogleIOException;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.google.calendar.util.GoogleCalendarUtils;
import com.bytechef.component.google.calendar.util.GoogleCalendarUtils.SyncedEvent;
import com.bytechef.google.commons.GoogleServices;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.util.DateTime;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.model.Event;
import com.google.api.services.calendar.model.Events;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cursor-based change listing for keeping a mirror of a calendar. A call without a sync token lists every event from
 * {@code timeMin} (a full sync); a call with one lists only what changed since, deletions included. One page per call:
 * the caller passes {@code nextPageToken} back until the last page returns {@code nextSyncToken}. An expired token
 * (Google answers 410) is reported as {@code fullSyncRequired}, not thrown, so the caller can start over.
 *
 * @author Ivica Cardic
 */
public class GoogleCalendarListChangedEventsAction {

    static final String SYNC_TOKEN = "syncToken";
    static final String TIME_MIN = "timeMin";
    static final String PAGE_TOKEN = "pageToken";

    private static final int MAX_RESULTS = 2500;
    private static final int GONE = 410;

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("listChangedEvents")
        .title("List Changed Events")
        .description(
            "Lists the events changed since a sync token, or every event from a start time when there is none. " +
                "Returns one page and the token for the next page or the next sync.")
        .help("", "https://docs.bytechef.io/reference/components/google-calendar_v1#list-changed-events")
        .properties(
            CALENDAR_ID_PROPERTY,
            string(SYNC_TOKEN)
                .label("Sync Token")
                .description("Token from a previous sync's last page. Blank lists every event from Time Min.")
                .required(false),
            string(TIME_MIN)
                .label("Time Min")
                .description("ISO-8601 instant. Used only without a sync token.")
                .required(false),
            string(PAGE_TOKEN)
                .label("Page Token")
                .description("Next page token from the previous call.")
                .required(false))
        .output(
            outputSchema(
                object()
                    .properties(
                        array("events")
                            .items(
                                object()
                                    .properties(
                                        string("id"), string("status"), string("summary"), string("start"),
                                        string("end"), bool("allDay"), string("transparency"), string("etag"),
                                        string("updated"), string("recurringEventId"))),
                        string("nextPageToken"),
                        string("nextSyncToken"),
                        bool("fullSyncRequired"))))
        .perform(GoogleCalendarListChangedEventsAction::perform);

    private GoogleCalendarListChangedEventsAction() {
    }

    public static Map<String, Object> perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        Calendar calendar = GoogleServices.getCalendar(connectionParameters);

        String syncToken = inputParameters.getString(SYNC_TOKEN);
        String timeMin = inputParameters.getString(TIME_MIN);
        String pageToken = inputParameters.getString(PAGE_TOKEN);

        Events events;

        try {
            Calendar.Events.List list = calendar.events()
                .list(inputParameters.getRequiredString(CALENDAR_ID))
                .setSingleEvents(true)
                .setShowDeleted(true)
                .setMaxResults(MAX_RESULTS);

            if (syncToken != null && !syncToken.isBlank()) {
                list.setSyncToken(syncToken);
            } else if (timeMin != null && !timeMin.isBlank()) {
                list.setTimeMin(new DateTime(timeMin));
            }

            if (pageToken != null && !pageToken.isBlank()) {
                list.setPageToken(pageToken);
            }

            events = list.execute();
        } catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() == GONE) {
                return result(List.of(), null, null, true);
            }

            throw translateGoogleIOException(e);
        } catch (IOException e) {
            throw translateGoogleIOException(e);
        }

        List<Event> items = events.getItems() == null ? List.of() : events.getItems();

        List<SyncedEvent> syncedEvents = items.stream()
            .map(GoogleCalendarUtils::createSyncedEvent)
            .toList();

        return result(syncedEvents, events.getNextPageToken(), events.getNextSyncToken(), false);
    }

    private static Map<String, Object> result(
        List<SyncedEvent> events, String nextPageToken, String nextSyncToken, boolean fullSyncRequired) {

        // HashMap, not Map.of: the tokens are null on most pages.
        Map<String, Object> result = new HashMap<>();

        result.put("events", events);
        result.put("nextPageToken", nextPageToken);
        result.put("nextSyncToken", nextSyncToken);
        result.put("fullSyncRequired", fullSyncRequired);

        return result;
    }
}
