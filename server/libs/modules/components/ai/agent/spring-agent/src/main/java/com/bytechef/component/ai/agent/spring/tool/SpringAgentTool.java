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

package com.bytechef.component.ai.agent.spring.tool;

import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.SPRING_AGENT;
import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.RUN;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.SPRING_AGENT_TOOL;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Property;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import java.util.List;

/**
 * A Spring Agent that another agent calls as a tool. It gets its own model, memory and guardrails, and the agent that
 * calls it only sees the answer.
 *
 * @author Ivica Cardic
 */
public class SpringAgentTool {

    private static final int VERSION = 1;

    public static ClusterElementDefinition<MultipleConnectionsToolFunction> of(
        List<Property> properties, MultipleConnectionsPerformFunction performFunction) {

        return ComponentDsl.<MultipleConnectionsToolFunction>clusterElement(SPRING_AGENT_TOOL)
            .title("Spring Agent")
            .description("Runs a group of agents on a prompt and returns their answer.")
            .properties(properties)
            .type(TOOLS)
            .object(
                () -> (inputParameters, connectionParameters, extensions, componentConnections, context) -> {
                    ClusterElementContext clusterElementContext = context;

                    return performFunction.apply(
                        inputParameters, componentConnections, extensions,
                        ((ClusterElementContextAware) clusterElementContext).toActionContext(
                            SPRING_AGENT, VERSION, RUN, null));
                });
    }

    private SpringAgentTool() {
    }
}
