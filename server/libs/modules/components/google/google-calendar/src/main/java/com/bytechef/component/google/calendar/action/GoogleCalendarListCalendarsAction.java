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

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.google.calendar.util.GoogleCalendarUtils;
import com.bytechef.google.commons.GoogleServices;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.model.CalendarListEntry;
import java.util.List;
import java.util.Map;

/**
 * Lists the calendars the connected account can write to, so an app can let its user pick one per person.
 *
 * @author Ivica Cardic
 */
public class GoogleCalendarListCalendarsAction {

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("listCalendars")
        .title("List Calendars")
        .description("Lists the calendars the connected account can add events to.")
        .help("", "https://docs.bytechef.io/reference/components/google-calendar_v1#list-calendars")
        .output(
            outputSchema(
                object()
                    .properties(
                        array("calendars")
                            .items(
                                object()
                                    .properties(
                                        string("id"), string("summary"), bool("primary"), string("accessRole"),
                                        string("timeZone"))))))
        .perform(GoogleCalendarListCalendarsAction::perform);

    private GoogleCalendarListCalendarsAction() {
    }

    public static Map<String, Object> perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        Calendar calendar = GoogleServices.getCalendar(connectionParameters);

        List<Map<String, Object>> calendars = GoogleCalendarUtils.getAllCalendarListEntries(calendar, "writer")
            .stream()
            .map(GoogleCalendarListCalendarsAction::toMap)
            .toList();

        return Map.of("calendars", calendars);
    }

    private static Map<String, Object> toMap(CalendarListEntry entry) {
        return Map.of(
            "id", entry.getId(), "summary", entry.getSummary() == null ? entry.getId() : entry.getSummary(),
            "primary", Boolean.TRUE.equals(entry.getPrimary()), "accessRole", entry.getAccessRole(),
            "timeZone", entry.getTimeZone() == null ? "" : entry.getTimeZone());
    }
}
