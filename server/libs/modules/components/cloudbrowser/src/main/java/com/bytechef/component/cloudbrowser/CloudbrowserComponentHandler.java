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

package com.bytechef.component.cloudbrowser;

import static com.bytechef.component.definition.ComponentDsl.component;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.cloudbrowser.action.CloudbrowserGetUsageAction;
import com.bytechef.component.cloudbrowser.action.CloudbrowserListBrowsersAction;
import com.bytechef.component.cloudbrowser.connection.CloudbrowserConnection;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.google.auto.service.AutoService;

@AutoService(ComponentHandler.class)
public class CloudbrowserComponentHandler implements ComponentHandler {

    private static final ComponentDefinition COMPONENT_DEFINITION = component("cloudbrowser")
        .title("Cloudbrowser")
        .description("Read workspace usage and browser inventory from Cloudbrowser.")
        .icon("path:assets/cloudbrowser.svg")
        .categories(ComponentCategory.DEVELOPER_TOOLS)
        .connection(CloudbrowserConnection.CONNECTION_DEFINITION)
        .actions(
            CloudbrowserGetUsageAction.ACTION_DEFINITION,
            CloudbrowserListBrowsersAction.ACTION_DEFINITION);

    @Override
    public ComponentDefinition getDefinition() {
        return COMPONENT_DEFINITION;
    }
}
