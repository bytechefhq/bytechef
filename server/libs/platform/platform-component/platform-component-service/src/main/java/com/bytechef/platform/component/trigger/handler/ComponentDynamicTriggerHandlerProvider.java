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

package com.bytechef.platform.component.trigger.handler;

import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.workflow.worker.security.JobPrincipalAuthenticationRunner;
import com.bytechef.platform.workflow.worker.trigger.handler.DynamicTriggerHandlerProvider;
import com.bytechef.platform.workflow.worker.trigger.handler.TriggerHandler;
import org.jspecify.annotations.Nullable;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@Order
public class ComponentDynamicTriggerHandlerProvider implements DynamicTriggerHandlerProvider {

    private final JobPrincipalAuthenticationRunner jobPrincipalAuthenticationRunner;
    private final TriggerDefinitionFacade triggerDefinitionFacade;

    public ComponentDynamicTriggerHandlerProvider(
        JobPrincipalAuthenticationRunner jobPrincipalAuthenticationRunner,
        TriggerDefinitionFacade triggerDefinitionFacade) {

        this.jobPrincipalAuthenticationRunner = jobPrincipalAuthenticationRunner;
        this.triggerDefinitionFacade = triggerDefinitionFacade;
    }

    @Override
    public @Nullable TriggerHandler getTriggerHandler(String type) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

        if (workflowNodeType.operation() == null) {
            return null;
        }

        return new ComponentTriggerHandler(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(),
            triggerDefinitionFacade, jobPrincipalAuthenticationRunner);
    }
}
