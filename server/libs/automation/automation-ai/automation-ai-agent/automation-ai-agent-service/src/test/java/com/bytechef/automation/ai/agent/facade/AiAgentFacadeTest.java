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

package com.bytechef.automation.ai.agent.facade;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.agent.channel.AgentChannelResolver;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.exception.AiAgentErrorType;
import com.bytechef.automation.ai.agent.service.AiAgentChannelService;
import com.bytechef.automation.ai.agent.service.AiAgentElementService;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.service.AiSkillVersionService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
@MockitoSettings(strictness = Strictness.LENIENT)
class AiAgentFacadeTest {

    private static final long AGENT_ID = 1L;
    private static final long ELEMENT_ID = 2L;
    private static final long SKILL_ID = 7L;

    @Mock
    private AgentChannelResolver agentChannelResolver;

    @Mock
    private AiAgentChannelService agentChannelService;

    @Mock
    private AiAgentElementService agentElementService;

    @InjectMocks
    private AiAgentFacadeImpl agentFacade;

    @Mock
    private AiAgentService agentService;

    @Mock
    private AiSkillVersionService aiSkillVersionService;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private WorkflowService workflowService;

    @Mock
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    @BeforeEach
    void beforeEach() {
        AiAgent agent = new AiAgent();

        agent.setId(AGENT_ID);
        agent.setTitle("Support Bot");
        agent.setUuid(UUID.randomUUID());

        AiAgentElement skillElement = new AiAgentElement(AGENT_ID, AiAgentElement.KIND_SKILL);

        skillElement.setId(ELEMENT_ID);
        skillElement.setReferenceId(SKILL_ID);

        ProjectWorkflow projectWorkflow = mock(ProjectWorkflow.class);

        when(projectWorkflow.getWorkflowId()).thenReturn("workflow");

        when(agentElementService.getAgentElement(ELEMENT_ID)).thenReturn(skillElement);
        when(agentElementService.getByAgentId(AGENT_ID)).thenReturn(List.of());
        when(agentService.getAgent(AGENT_ID)).thenReturn(agent);
        when(aiSkillVersionService.fetchSelectableVersion(anyLong(), any())).thenReturn(Optional.empty());
        when(aiSkillVersionService.fetchSelectableVersion(SKILL_ID, 2)).thenReturn(Optional.of(new AiSkillVersion()));
        when(projectService.getProject(anyLong())).thenReturn(mock(Project.class));
        when(projectWorkflowService.fetchProjectWorkflow(anyLong(), anyInt(), any()))
            .thenReturn(Optional.of(projectWorkflow));
        when(workflowService.getWorkflow(any())).thenReturn(mock(Workflow.class));
    }

    @Test
    void testASkillElementTakesAnExistingVersion() {
        agentFacade.addAgentElement(AGENT_ID, AiAgentElement.KIND_SKILL, SKILL_ID, Map.of("version", 2), null);
        agentFacade.updateAgentElement(ELEMENT_ID, Map.of("version", "2"), null);

        verify(agentElementService).create(any());
        verify(agentElementService).update(any());
    }

    @Test
    void testASkillElementWithoutAVersionIsNotChecked() {
        agentFacade.addAgentElement(AGENT_ID, AiAgentElement.KIND_SKILL, SKILL_ID, Map.of(), null);
        agentFacade.updateAgentElement(ELEMENT_ID, Map.of(), null);

        verifyNoInteractions(aiSkillVersionService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "9", "latest", "0"
    })
    void testASkillElementRejectsAVersionThatDoesNotExist(String version) {
        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                AGENT_ID, AiAgentElement.KIND_SKILL, SKILL_ID, Map.of("version", version), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("has no version '" + version + "'")
                    .extracting("errorKey")
                    .isEqualTo(AiAgentErrorType.SKILL_VERSION_NOT_FOUND.getErrorKey());
        assertThatThrownBy(() -> agentFacade.updateAgentElement(ELEMENT_ID, Map.of("version", version), null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("has no version '" + version + "'");

        verify(agentElementService, never()).create(any());
        verify(agentElementService, never()).update(any());
    }
}
