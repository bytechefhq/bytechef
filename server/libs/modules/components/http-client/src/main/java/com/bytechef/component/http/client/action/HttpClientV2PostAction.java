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

package com.bytechef.component.http.client.action;

import static com.bytechef.component.definition.ComponentDsl.action;

import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context.Http.RequestMethod;
import com.bytechef.component.http.client.constant.HttpClientConstants;
import com.bytechef.component.http.client.util.HttpClientActionUtils;

/**
 * @author Marko Kriskovic
 */
public class HttpClientV2PostAction {

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("post")
        .title("POST")
        .description(
            "The POST method submits an entity to the specified resource, often causing a change in state or side effects on the server.")
        .properties(
            HttpClientActionUtils.toArray(
                HttpClientConstants.COMMON_PROPERTIESV2,
                HttpClientActionUtils.options(true),
                HttpClientActionUtils.idempotencyOptions()))
        .output()
        .help("", "https://docs.bytechef.io/reference/components/http-client_v1#post")
        .perform(HttpClientActionUtils.getPerformV2(RequestMethod.POST));
}
