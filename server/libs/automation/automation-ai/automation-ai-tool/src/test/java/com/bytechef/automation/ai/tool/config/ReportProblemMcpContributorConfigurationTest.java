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

package com.bytechef.automation.ai.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.platform.ai.tool.ReportProblemToolCallbackProvider;
import com.bytechef.platform.constant.PlatformType;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@SuppressWarnings("unchecked")
class ReportProblemMcpContributorConfigurationTest {

    private final ObjectProvider<ReportProblemToolCallbackProvider> reportProblemToolCallbackProviderProvider =
        mock(ObjectProvider.class);

    private final McpServerToolCallbackContributor mcpServerToolCallbackContributor =
        new ReportProblemMcpContributorConfiguration().reportProblemMcpContributor(
            reportProblemToolCallbackProviderProvider);

    @Test
    void testMcpContributorOffersTheLinkToolToBothPlatforms() {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider =
            mock(ReportProblemToolCallbackProvider.class);
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(reportProblemToolCallbackProvider.getLinkToolCallbacks()).thenReturn(List.of(toolCallback));
        when(reportProblemToolCallbackProviderProvider.getIfAvailable()).thenReturn(reportProblemToolCallbackProvider);

        assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).containsExactly(toolCallback);
        assertThat(mcpServerToolCallbackContributor.getPlatformTypes("reportProblem"))
            .containsExactlyInAnyOrder(PlatformType.AUTOMATION, PlatformType.EMBEDDED);
    }

    @Test
    void testMcpContributorOffersNothingWithoutTheProvider() {
        assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).isEmpty();
    }
}
