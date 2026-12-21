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

package com.bytechef.automation.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.configuration.facade.ProjectWorkflowTestFacade;
import com.bytechef.automation.configuration.tool.ScopedProjectGuard;
import com.bytechef.automation.configuration.tool.WorkflowTestTools;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class ProjectAgentToolCallbackContributorConfigurationTest {

    private static final String TEST_WORKFLOW = "testWorkflow";

    @Test
    void testAiHubOffersTestWorkflowWithApproval() {
        List<ContributedToolCallback> contributedToolCallbacks = contributor(true).getToolCallbacks(
            AgentToolScope.AI_HUB);

        assertThat(contributedToolCallbacks)
            .filteredOn(contributedToolCallback -> TEST_WORKFLOW.equals(
                contributedToolCallback.toolCallback()
                    .getToolDefinition()
                    .name()))
            .singleElement()
            .satisfies(contributedToolCallback -> assertThat(contributedToolCallback.approvalRequired()).isTrue());
    }

    @Test
    void testAiHubAskDoesNotOfferTestWorkflow() {
        assertThat(contributor(true).getToolCallbacks(AgentToolScope.AI_HUB_ASK))
            .extracting(contributedToolCallback -> contributedToolCallback.toolCallback()
                .getToolDefinition()
                .name())
            .doesNotContain(TEST_WORKFLOW);
    }

    @Test
    void testAiHubOmitsTestWorkflowWhenTheToolsAreAbsent() {
        assertThat(contributor(false).getToolCallbacks(AgentToolScope.AI_HUB))
            .extracting(contributedToolCallback -> contributedToolCallback.toolCallback()
                .getToolDefinition()
                .name())
            .doesNotContain(TEST_WORKFLOW);
    }

    @SuppressWarnings("unchecked")
    private static AgentToolCallbackContributor contributor(boolean withWorkflowTestTools) {
        ObjectProvider<WorkflowTestTools> workflowTestToolsProvider = mock(ObjectProvider.class);

        if (withWorkflowTestTools) {
            when(workflowTestToolsProvider.getIfAvailable()).thenReturn(
                new WorkflowTestTools(mock(ProjectWorkflowTestFacade.class), mock(ScopedProjectGuard.class)));
        }

        ProjectAgentToolCallbackContributorConfiguration configuration =
            new ProjectAgentToolCallbackContributorConfiguration();

        return configuration.projectAgentToolCallbackContributor(
            mock(ObjectProvider.class), mock(ObjectProvider.class), mock(ObjectProvider.class),
            mock(ObjectProvider.class), mock(ObjectProvider.class), workflowTestToolsProvider);
    }
}
