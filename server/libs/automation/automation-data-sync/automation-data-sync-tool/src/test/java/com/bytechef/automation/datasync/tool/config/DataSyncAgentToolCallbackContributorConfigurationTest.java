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

package com.bytechef.automation.datasync.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.datasync.tool.DataSyncToolCallbacksFactory;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.scheduler.TriggerScheduler;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class DataSyncAgentToolCallbackContributorConfigurationTest {

    private static final String[] READ_TOOL_NAMES = {
        "listDataSyncs", "getDataSync", "searchDataSyncOperations", "listDataSyncFields"
    };

    @Test
    void testAskScopeGetsOnlyTheReadTools() {
        List<ContributedToolCallback> contributedToolCallbacks = contribute(AgentToolScope.AI_HUB_ASK);

        assertThat(contributedToolCallbacks).extracting(ContributedToolCallback::name)
            .containsExactlyInAnyOrder(READ_TOOL_NAMES)
            .allMatch(ToolApprovalDefaults::isReadOnlyByPrefix);
        assertThat(contributedToolCallbacks).noneMatch(ContributedToolCallback::approvalRequired);
    }

    @Test
    void testBuildScopeGetsEveryTool() {
        assertThat(contribute(AgentToolScope.AI_HUB)).extracting(ContributedToolCallback::name)
            .containsExactlyInAnyOrderElementsOf(DataSyncMcpContributorConfiguration.DATA_SYNC_TOOL_NAMES);
    }

    @Test
    void testDeleteAndRunNeedApproval() {
        assertThat(contribute(AgentToolScope.AI_HUB)).filteredOn(ContributedToolCallback::approvalRequired)
            .extracting(ContributedToolCallback::name)
            .containsExactlyInAnyOrder("deleteDataSync", "runDataSyncDeployment");
    }

    @Test
    void testOtherScopesGetNothing() {
        EnumSet<AgentToolScope> otherScopes = EnumSet.complementOf(
            EnumSet.of(AgentToolScope.AI_HUB, AgentToolScope.AI_HUB_ASK));

        for (AgentToolScope scope : otherScopes) {
            assertThat(contribute(scope)).isEmpty();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void testContributesNothingWithoutTheDataSyncModules() {
        AgentToolCallbackContributor contributor = new DataSyncAgentToolCallbackContributorConfiguration()
            .dataSyncAgentToolCallbackContributor(mock(ObjectProvider.class));

        assertThat(contributor.getToolCallbacks(AgentToolScope.AI_HUB)).isEmpty();
        assertThat(contributor.getToolCallbacks(AgentToolScope.AI_HUB_ASK)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static List<ContributedToolCallback> contribute(AgentToolScope scope) {
        ObjectProvider<DataSyncToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(
            new DataSyncToolCallbacksFactory(
                mock(ClusterElementDefinitionService.class), mock(ComponentDefinitionService.class),
                mock(DataSyncFacade.class), mock(TriggerScheduler.class)));

        AgentToolCallbackContributor contributor = new DataSyncAgentToolCallbackContributorConfiguration()
            .dataSyncAgentToolCallbackContributor(provider);

        return contributor.getToolCallbacks(scope);
    }
}
