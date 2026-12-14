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

public class CloudbrowserGetUsageAction {

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("getUsage")
        .title("Get Usage")
        .description("Get the plan allowance and current browser concurrency for the connected workspace.")
        .output(outputSchema(object().properties(
            string("plan"),
            integer("remainingSeconds").description("Remaining seconds in the standard plan allowance."),
            integer("runningBrowsers").description("All occupied browser slots, including pending reservations."),
            integer("concurrencyLimit").description("Maximum occupied browser slots for the workspace."),
            string("periodEndsAt").description("End of the current usage period as an ISO 8601 timestamp."))))
        .perform(CloudbrowserGetUsageAction::perform);

    private CloudbrowserGetUsageAction() {
    }

    public static Map<String, Object> perform(
        Parameters inputParameters, Parameters connectionParameters, Context context) {

        return context.http(http -> http.get("/usage"))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }
}
