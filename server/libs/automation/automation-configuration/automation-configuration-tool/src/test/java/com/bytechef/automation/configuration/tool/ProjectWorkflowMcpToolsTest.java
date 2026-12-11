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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.tool.model.ProjectWorkflowInfo;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ProjectWorkflowMcpToolsTest {

    private static final String DEFINITION = "{\"label\":\"Notify Slack\",\"tasks\":[]}";

    private final ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
    private final ProjectWorkflowMcpTools projectWorkflowMcpTools = new ProjectWorkflowMcpTools(
        new ProjectWorkflowLifecycleTools(projectWorkflowTools));
    private final ToolContext toolContext = new ToolContext(Map.of());

    @Test
    void testCreatesAnEmptyWorkflowWithoutADefinition() {
        projectWorkflowMcpTools.createProjectWorkflow(7L, "Notify Slack", "Posts to Slack", null, toolContext);

        verify(projectWorkflowTools).createProjectWorkflow(
            7L, ProjectWorkflowLifecycleTools.emptyDefinition("Notify Slack", "Posts to Slack"), toolContext);
    }

    @Test
    void testCreatesAnEmptyWorkflowForABlankDefinition() {
        projectWorkflowMcpTools.createProjectWorkflow(7L, "Notify Slack", null, "  ", toolContext);

        verify(projectWorkflowTools).createProjectWorkflow(
            7L, ProjectWorkflowLifecycleTools.emptyDefinition("Notify Slack", null), toolContext);
    }

    @Test
    void testSavesTheGivenDefinitionThroughTheValidatingCreate() {
        ProjectWorkflowInfo projectWorkflowInfo = mock(ProjectWorkflowInfo.class);

        when(projectWorkflowTools.createProjectWorkflow(7L, DEFINITION, toolContext)).thenReturn(projectWorkflowInfo);

        assertThat(projectWorkflowMcpTools.createProjectWorkflow(7L, "Ignored", null, DEFINITION, toolContext))
            .isSameAs(projectWorkflowInfo);
    }

    @Test
    void testADefinitionWithErrorsCreatesNothing() {
        when(projectWorkflowTools.createProjectWorkflow(eq(7L), eq(DEFINITION), any()))
            .thenThrow(new IllegalArgumentException("definition has errors"));

        assertThatThrownBy(
            () -> projectWorkflowMcpTools.createProjectWorkflow(7L, "Notify Slack", null, DEFINITION, toolContext))
                .hasMessage("definition has errors");

        verify(projectWorkflowTools, never()).createProjectWorkflow(
            anyLong(), eq(ProjectWorkflowLifecycleTools.emptyDefinition("Notify Slack", null)), any());
        verify(projectWorkflowTools).createProjectWorkflow(anyLong(), anyString(), any());
    }
}
