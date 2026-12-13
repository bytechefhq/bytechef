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

package com.bytechef.automation.ai.a2a.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.domain.Project;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class ListA2aEligibleToolCallbacksIntTest extends AbstractA2aServerToolIntTest {

    @Test
    void testListsOnlyTheWorkspaceProjectsWithAPublishedVersion() {
        Project project = createPublishedProject(workspaceId, "Tickets", createWorkflow("Triage"));

        createProject(workspaceId, "Drafts");
        createPublishedProject(createWorkspace("Sales"), "Leads", createWorkflow("Qualify"));

        JsonNode result = callTool("listA2aEligibleProjects", "{}");

        assertThat(result.size()).isEqualTo(1);
        assertThat(result.at("/0/projectId")
            .asLong()).isEqualTo(project.getId());
        assertThat(result.at("/0/name")
            .asString()).isEqualTo("Tickets");
        assertThat(result.at("/0/publishedVersions")
            .size()).isEqualTo(1);
        assertThat(result.at("/0/publishedVersions/0")
            .asInt()).isEqualTo(1);
    }

    @Test
    void testListsOnlyTheWorkflowsAnA2aMessageCanStart() {
        String workflowId = createWorkflow("Triage");
        String scheduledWorkflowId = createWorkflow("Nightly report", "schedule/v1/everyDay");

        Project project = createPublishedProject(workspaceId, "Tickets", workflowId, scheduledWorkflowId);

        JsonNode result = callTool(
            "listA2aEligibleWorkflows", "{\"projectId\":" + project.getId() + ",\"projectVersion\":1}");

        assertThat(result.size()).isEqualTo(1);
        assertThat(result.at("/0/workflowId")
            .asString()).isEqualTo(workflowId);
        assertThat(result.at("/0/label")
            .asString()).isEqualTo("Triage");
    }

    @Test
    void testRefusesTheWorkflowsOfAProjectOfAnotherWorkspace() {
        Project project = createPublishedProject(createWorkspace("Sales"), "Leads", createWorkflow("Qualify"));

        JsonNode result = callTool(
            "listA2aEligibleWorkflows", "{\"projectId\":" + project.getId() + ",\"projectVersion\":1}");

        assertThat(result.path("error")
            .asString()).contains("Project " + project.getId() + " not found in this workspace");
    }
}
