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

import com.bytechef.automation.ai.a2a.domain.A2aProject;
import com.bytechef.automation.ai.a2a.domain.A2aProjectWorkflow;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.commons.util.JsonUtils;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class GetA2aServerToolCallbackIntTest extends AbstractA2aServerToolIntTest {

    @Test
    void testReturnsTheServerWithItsProjectsAndSkillsButNotTheSecretKey() {
        A2aServer a2aServer = createA2aServer(workspaceId);

        String workflowId = createWorkflow("Triage");

        Project project = createPublishedProject(workspaceId, "Tickets", workflowId);

        A2aProject a2aProject = attachProject(a2aServer, project, workflowId);

        List<A2aProjectWorkflow> skills = getSkills(a2aProject);

        A2aProjectWorkflow skill = skills.getFirst();

        a2aProjectWorkflowFacade.updateA2aProjectWorkflowSkill(skill.getId(), "Triage ticket", null);

        String result = callToolForText("getA2aServer", "{\"a2aServerId\":" + a2aServer.getId() + "}", workspaceId);

        assertThat(result).doesNotContain(a2aServer.getSecretKey(), "secretKey");

        JsonNode resultNode = JsonUtils.readTree(result);

        assertThat(resultNode.at("/server/id")
            .asLong()).isEqualTo(a2aServer.getId());
        assertThat(resultNode.at("/server/name")
            .asString()).isEqualTo("Support agent");
        assertThat(resultNode.at("/server/environment")
            .asString()).isEqualTo("PRODUCTION");
        assertThat(resultNode.at("/projects/0/a2aProjectId")
            .asLong()).isEqualTo(a2aProject.getId());
        assertThat(resultNode.at("/projects/0/projectName")
            .asString()).isEqualTo("Tickets");
        assertThat(resultNode.at("/projects/0/projectVersion")
            .asInt()).isEqualTo(1);
        assertThat(resultNode.at("/projects/0/skills/0/a2aProjectWorkflowId")
            .asLong()).isEqualTo(skill.getId());
        assertThat(resultNode.at("/projects/0/skills/0/workflowId")
            .asString()).isEqualTo(workflowId);
        assertThat(resultNode.at("/projects/0/skills/0/workflowLabel")
            .asString()).isEqualTo("Triage");
        assertThat(resultNode.at("/projects/0/skills/0/skillName")
            .asString()).isEqualTo("Triage ticket");
    }

    @Test
    void testRefusesAServerOfAnotherWorkspace() {
        A2aServer a2aServer = createA2aServer(createWorkspace("Sales"));

        JsonNode result = callTool("getA2aServer", "{\"a2aServerId\":" + a2aServer.getId() + "}");

        assertThat(result.path("error")
            .asString()).isEqualTo(
                "A2A server " + a2aServer.getId() +
                    " not found in this workspace. Check the id with listA2aServers.");
    }

    @Test
    void testRequiresTheServerId() {
        JsonNode result = callTool("getA2aServer", "{}");

        assertThat(result.path("error")
            .asString()).isEqualTo("a2aServerId is required");
    }

    @Test
    void testReportsAMissingWorkspaceContext() {
        A2aServer a2aServer = createA2aServer(workspaceId);

        ToolCallback toolCallback = getToolCallback("getA2aServer");

        String result = toolCallback.call(
            "{\"a2aServerId\":" + a2aServer.getId() + "}", new ToolContext(Map.of()));

        JsonNode resultNode = JsonUtils.readTree(result);

        assertThat(resultNode.path("error")
            .asString()).isEqualTo(AbstractA2aServerToolCallback.WORKSPACE_UNAVAILABLE_MESSAGE);
    }
}
