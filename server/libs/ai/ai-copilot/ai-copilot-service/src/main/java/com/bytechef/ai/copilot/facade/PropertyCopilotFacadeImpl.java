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

package com.bytechef.ai.copilot.facade;

import com.bytechef.ai.copilot.property.PropertyCopilotExplanation;
import com.bytechef.ai.copilot.property.PropertyCopilotGenerator;
import com.bytechef.ai.copilot.property.PropertyCopilotRequest;
import com.bytechef.ai.copilot.property.PropertyCopilotResult;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
@SuppressFBWarnings("EI")
class PropertyCopilotFacadeImpl implements PropertyCopilotFacade {

    private final PropertyCopilotGenerator propertyCopilotGenerator;

    PropertyCopilotFacadeImpl(Optional<PropertyCopilotGenerator> propertyCopilotGenerator) {
        this.propertyCopilotGenerator = propertyCopilotGenerator.orElse(null);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId("
        + "#request.workflowId, 'WORKFLOW_VIEW', #request.environmentId)")
    public PropertyCopilotExplanation explainPropertyValue(PropertyCopilotRequest request) {
        return getPropertyCopilotGenerator().explain(request);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId("
        + "#request.workflowId, 'WORKFLOW_VIEW', #request.environmentId)")
    public PropertyCopilotResult generatePropertyValue(PropertyCopilotRequest request) {
        return getPropertyCopilotGenerator().generate(request);
    }

    private PropertyCopilotGenerator getPropertyCopilotGenerator() {
        if (propertyCopilotGenerator == null) {
            throw new IllegalStateException("Property Copilot is not enabled");
        }

        return propertyCopilotGenerator;
    }
}
