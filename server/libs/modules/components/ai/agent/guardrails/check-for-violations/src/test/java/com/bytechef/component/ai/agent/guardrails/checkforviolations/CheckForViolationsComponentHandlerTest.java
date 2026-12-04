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

package com.bytechef.component.ai.agent.guardrails.checkforviolations;

import static com.bytechef.platform.component.definition.ai.agent.ModelFunction.MODEL;
import static com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailCheckFunction.CHECK_FOR_VIOLATIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.component.ai.agent.guardrails.checkforviolations.cluster.CheckForViolations;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.platform.component.definition.CheckForViolationsComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
public class CheckForViolationsComponentHandlerTest {

    @Test
    public void testGetComponentDefinition() {
        ClusterElementDefinitionService clusterElementDefinitionService =
            mock(ClusterElementDefinitionService.class);

        CheckForViolationsComponentHandler checkForViolationsComponentHandler = new CheckForViolationsComponentHandler(
            new CheckForViolations(clusterElementDefinitionService));

        JsonFileAssert.assertEquals(
            "definition/checkForViolations_v1.json", checkForViolationsComponentHandler.getDefinition());
    }

    @Test
    public void testModelClusterElementTypeIsOptional() {
        CheckForViolationsComponentHandler checkForViolationsComponentHandler = new CheckForViolationsComponentHandler(
            new CheckForViolations(mock(ClusterElementDefinitionService.class)));

        CheckForViolationsComponentDefinition componentDefinition =
            (CheckForViolationsComponentDefinition) checkForViolationsComponentHandler.getDefinition();

        List<ClusterElementType> clusterElementTypes = componentDefinition.getClusterElementTypes();

        assertThat(clusterElementTypes)
            .extracting(ClusterElementType::name)
            .containsExactly(MODEL.name(), CHECK_FOR_VIOLATIONS.name());

        ClusterElementType modelClusterElementType = clusterElementTypes.getFirst();

        assertThat(modelClusterElementType.key()).isEqualTo(MODEL.key());
        assertThat(modelClusterElementType.required()).isFalse();
    }
}
