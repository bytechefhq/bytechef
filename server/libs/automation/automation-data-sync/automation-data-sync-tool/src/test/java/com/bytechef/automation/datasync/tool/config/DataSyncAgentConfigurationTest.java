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

import com.agui.core.exception.AGUIException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.agent.AiAgentSpringAIAgent;
import com.bytechef.ai.copilot.tool.InteractivePickerToolCallbacks;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.datasync.tool.DataSyncCopilotSource;
import com.bytechef.automation.datasync.tool.DataSyncToolCallbacksFactory;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.scheduler.TriggerScheduler;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ClassPathResource;

/**
 * @author Ivica Cardic
 */
class DataSyncAgentConfigurationTest {

    private final ComponentTools componentTools = new ComponentTools(
        mock(ActionDefinitionFacade.class), mock(ComponentDefinitionFacade.class), mock(TriggerDefinitionFacade.class),
        mock(VectorStore.class));
    private final DataSyncAgentConfiguration dataSyncAgentConfiguration = new DataSyncAgentConfiguration();
    private final DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory = new DataSyncToolCallbacksFactory(
        mock(ClusterElementDefinitionService.class), mock(ComponentDefinitionService.class),
        mock(DataSyncFacade.class), mock(TriggerScheduler.class));
    private final InteractivePickerToolCallbacks interactivePickerToolCallbacks =
        mock(InteractivePickerToolCallbacks.class);
    private final SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

    @BeforeEach
    void beforeEach() {
        when(interactivePickerToolCallbacks.read()).thenReturn(List.of());
        when(interactivePickerToolCallbacks.write()).thenReturn(List.of());
    }

    @Test
    void testAgentsAreRegisteredUnderTheDataSyncSource() throws AGUIException {
        AiAgentSpringAIAgent askSpringAIAgent = dataSyncAgentConfiguration.dataSyncAskSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), componentTools, dataSyncToolCallbacksFactory,
            interactivePickerToolCallbacks, new ClassPathResource("prompt_data_sync_ask.txt"),
            securityContextRehydrator, mock(OverrideChatClientResolver.class));
        AiAgentSpringAIAgent buildSpringAIAgent = dataSyncAgentConfiguration.dataSyncBuildSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), componentTools, dataSyncToolCallbacksFactory,
            interactivePickerToolCallbacks, new ClassPathResource("prompt_data_sync_build.txt"),
            securityContextRehydrator, mock(OverrideChatClientResolver.class));

        assertThat(askSpringAIAgent.getAgentId()).isEqualTo(DataSyncCopilotSource.DATA_SYNC.agentId(Mode.ASK));
        assertThat(buildSpringAIAgent.getAgentId()).isEqualTo(DataSyncCopilotSource.DATA_SYNC.agentId(Mode.BUILD));
    }

    @Test
    void testAskOffersOnlyReadTools() {
        assertThat(
            dataSyncAgentConfiguration.readToolCallbacks(
                componentTools, dataSyncToolCallbacksFactory, interactivePickerToolCallbacks,
                securityContextRehydrator))
                    .extracting(DataSyncAgentConfigurationTest::getName)
                    .containsExactlyInAnyOrder(
                        "listDataSyncs", "getDataSync", "searchDataSyncOperations", "listDataSyncFields",
                        "getClusterElement");
    }

    @Test
    void testBuildOffersNoToolThatDeletesOrRunsADataSync() {
        assertThat(
            dataSyncAgentConfiguration.writeToolCallbacks(
                componentTools, dataSyncToolCallbacksFactory, interactivePickerToolCallbacks,
                securityContextRehydrator))
                    .extracting(DataSyncAgentConfigurationTest::getName)
                    .containsExactlyInAnyOrder(
                        "listDataSyncs", "getDataSync", "searchDataSyncOperations", "listDataSyncFields",
                        "createDataSync", "updateDataSync", "setDataSyncElement", "updateDataSyncElement",
                        "setDataSyncMapping", "setDataSyncTrigger", "getClusterElement");
    }

    private static String getName(ToolCallback toolCallback) {
        return toolCallback.getToolDefinition()
            .name();
    }
}
