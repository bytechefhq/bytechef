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

package com.bytechef.component.bash;

import static com.bytechef.component.definition.ComponentDsl.component;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.bash.action.BashExecuteAction;
import com.bytechef.component.definition.ComponentDefinition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * The Bash component executes arbitrary Bash scripts.
 *
 * @author Ivica Cardic
 */
@Component("bash_v1_ComponentHandler")
@ConditionalOnProperty(prefix = "bytechef.component.bash", name = "enabled", havingValue = "true")
public class BashComponentHandler implements ComponentHandler {

    private static final ComponentDefinition COMPONENT_DEFINITION = component("bash")
        .title("Bash")
        .description("Runs arbitrary Bash scripts on the server. Deprecated: use the Script component's Bash action.")
        .icon("path:assets/bash.svg")
        .actions(BashExecuteAction.ACTION_DEFINITION);

    @Override
    public ComponentDefinition getDefinition() {
        return COMPONENT_DEFINITION;
    }
}
