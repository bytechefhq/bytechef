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
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class UpdateA2aSkillToolCallbackIntTest extends AbstractA2aServerToolIntTest {

    private A2aProject a2aProject;
    private A2aServer a2aServer;
    private long skillId;

    @BeforeEach
    void beforeEach() {
        a2aServer = createA2aServer(workspaceId);

        String workflowId = createWorkflow("Triage");

        Project project = createPublishedProject(workspaceId, "Tickets", workflowId);

        a2aProject = attachProject(a2aServer, project, workflowId);

        A2aProjectWorkflow skill = getSkill();

        skillId = skill.getId();

        a2aProjectWorkflowFacade.updateA2aProjectWorkflowSkill(skillId, "Triage ticket", "Sorts tickets");
    }

    @Test
    void testDisablesTheSkillAndSetsItsNameLeavingTheDescriptionUnchanged() {
        JsonNode result = callTool(
            "updateA2aSkill", toolInput(a2aServer, ",\"enabled\":false,\"skillName\":\"Classify ticket\""));

        assertThat(result.path("enabled")
            .asBoolean()).isFalse();
        assertThat(result.path("skillName")
            .asString()).isEqualTo("Classify ticket");

        A2aProjectWorkflow skill = getSkill();

        assertThat(skill.isEnabled()).isFalse();
        assertThat(skill.getSkillName()).isEqualTo("Classify ticket");
        assertThat(skill.getSkillDescription()).isEqualTo("Sorts tickets");
    }

    @Test
    void testOnlyTogglesTheSkillWhenNoTextIsSupplied() {
        callTool("updateA2aSkill", toolInput(a2aServer, ",\"enabled\":false"));

        A2aProjectWorkflow skill = getSkill();

        assertThat(skill.isEnabled()).isFalse();
        assertThat(skill.getSkillName()).isEqualTo("Triage ticket");
        assertThat(skill.getSkillDescription()).isEqualTo("Sorts tickets");
    }

    @Test
    void testRefusesASkillOfAnotherServer() {
        A2aServer otherA2aServer = createA2aServer(workspaceId);

        JsonNode result = callTool("updateA2aSkill", toolInput(otherA2aServer, ",\"enabled\":false"));

        assertThat(result.path("error")
            .asString()).contains("Skill " + skillId + " does not belong to A2A server " + otherA2aServer.getId());

        A2aProjectWorkflow skill = getSkill();

        assertThat(skill.isEnabled()).isTrue();
    }

    @Test
    void testRejectsAnUpdateWithoutFields() {
        JsonNode result = callTool("updateA2aSkill", toolInput(a2aServer, ""));

        assertThat(result.path("error")
            .asString()).contains("at least one of enabled, skillName or skillDescription");
    }

    private A2aProjectWorkflow getSkill() {
        List<A2aProjectWorkflow> skills = getSkills(a2aProject);

        assertThat(skills).hasSize(1);

        return skills.getFirst();
    }

    private String toolInput(A2aServer server, String fields) {
        return "{\"a2aServerId\":" + server.getId() + ",\"a2aProjectWorkflowId\":" + skillId + fields + "}";
    }
}
