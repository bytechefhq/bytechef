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

package com.bytechef.component.cloudbrowser.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import java.util.Map;

public class CloudbrowserListBrowsersAction {

    private static final String CURSOR = "cursor";
    private static final String LIMIT = "limit";
    private static final int DEFAULT_LIMIT = 20;

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("listBrowsers")
        .title("List Browsers")
        .description("List one page of browsers belonging to the connected workspace.")
        .properties(
            integer(LIMIT)
                .label("Page Size")
                .description("Maximum number of browsers to return in this page.")
                .minValue(1)
                .maxValue(100)
                .defaultValue(DEFAULT_LIMIT),
            string(CURSOR)
                .label("Cursor")
                .description("The next cursor from a previous page. Leave empty for the first page."))
        .output(outputSchema(object().properties(
            array("items").items(object().properties(
                string("id"),
                string("name"),
                string("status"),
                string("browserType"))),
            string("nextCursor").description("Cursor for the next page. Null at the end of the list."))))
        .perform(CloudbrowserListBrowsersAction::perform);

    private CloudbrowserListBrowsersAction() {
    }

    public static Map<String, Object> perform(
        Parameters inputParameters, Parameters connectionParameters, Context context) {

        Http.Executor request = context.http(http -> http.get("/browsers"))
            .queryParameters(LIMIT, inputParameters.getInteger(LIMIT, DEFAULT_LIMIT));

        String cursor = inputParameters.getString(CURSOR);

        if (cursor != null && !cursor.isBlank()) {
            request.queryParameter(CURSOR, cursor);
        }

        return request.configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }
}
