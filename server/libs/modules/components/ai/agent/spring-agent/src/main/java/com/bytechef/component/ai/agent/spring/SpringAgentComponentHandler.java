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

package com.bytechef.component.ai.agent.spring;

import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.SPRING_AGENT;
import static com.bytechef.component.definition.ComponentDsl.component;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.ai.agent.spring.action.SpringAgentRunAction;
import com.bytechef.component.ai.agent.spring.cluster.SpringAgentMembers;
import com.bytechef.component.ai.agent.tool.AgentToolCallingManagerFactory;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.definition.AbstractComponentDefinitionWrapper;
import com.bytechef.platform.component.definition.SpringAgentComponentDefinition;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component(SPRING_AGENT + "_v1_ComponentHandler")
public class SpringAgentComponentHandler implements ComponentHandler {

    private final SpringAgentComponentDefinition componentDefinition;

    public SpringAgentComponentHandler(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        AgentToolCallingManagerFactory agentToolCallingManagerFactory,
        List<ComponentRuleEnforcer> componentRuleEnforcers,
        Evaluator evaluator) {

        this.componentDefinition = new SpringAgentComponentDefinitionImpl(
            component(SPRING_AGENT)
                .title("Spring Agent")
                .description(
                    "Runs one or more agents as a single task. Agents can be arranged as a sequence, in parallel, by " +
                        "condition, in a loop or as a graph.")
                .icon("path:assets/spring-agent.svg")
                .categories(ComponentCategory.ARTIFICIAL_INTELLIGENCE)
                .actions(
                    SpringAgentRunAction.of(
                        aiAgentToolFacade, clusterElementDefinitionService, agentToolCallingManagerFactory,
                        componentRuleEnforcers, evaluator),
                    SpringAgentRunAction.streamOf(
                        aiAgentToolFacade, clusterElementDefinitionService, agentToolCallingManagerFactory,
                        componentRuleEnforcers, evaluator))
                .clusterElements(
                    CollectionUtils.concat(
                        SpringAgentMembers.all(),
                        SpringAgentRunAction.toolOf(
                            aiAgentToolFacade, clusterElementDefinitionService, agentToolCallingManagerFactory,
                            componentRuleEnforcers, evaluator))));
    }

    @Override
    public ComponentDefinition getDefinition() {
        return componentDefinition;
    }

    private static class SpringAgentComponentDefinitionImpl extends AbstractComponentDefinitionWrapper
        implements SpringAgentComponentDefinition {

        private SpringAgentComponentDefinitionImpl(ComponentDefinition componentDefinition) {
            super(componentDefinition);
        }
    }
}
