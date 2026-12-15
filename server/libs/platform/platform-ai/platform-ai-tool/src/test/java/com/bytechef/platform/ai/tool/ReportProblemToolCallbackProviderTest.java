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

package com.bytechef.platform.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ReportProblemToolCallbacks;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.tool.config.ReportProblemAgentToolCallbackContributorConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ReportProblemToolCallbackProviderTest {

    private static final String REPORT_BUG_URL = "https://github.com/bytechefhq/bytechef/issues";

    @Test
    void testChatReportCarriesNoLink() {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL);

        Map<String, ?> problemReport = call(
            reportProblemToolCallbackProvider.getToolCallbacks(), "Mail jane@acme.com about the wrong column");

        assertThat(problemReport.get("kind")).isEqualTo("problem-report");
        assertThat(problemReport.get("issueUrl")).isNull();
        assertThat(problemReport.get("version")).isEqualTo("1.2.3");
        assertThat(problemReport.get("stepsToReproduce")).isEqualTo("1. Create a workflow\n2. Run it");
        assertThat(String.valueOf(problemReport.get("description")))
            .contains("[email removed]")
            .doesNotContain("jane");
        assertThat(String.valueOf(problemReport.get("additionalContext")))
            .contains("Edition: CE", "AI model: OPENAI / gpt-test", "Tools: updateWorkflow");
    }

    @Test
    void testMcpReportCarriesAFilledInLink() {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL + "/");

        Map<String, ?> problemReport = call(
            reportProblemToolCallbackProvider.getLinkToolCallbacks(), "Mail jane@acme.com about the wrong column");

        assertThat(String.valueOf(problemReport.get("issueUrl")))
            .startsWith(REPORT_BUG_URL + "/new?template=bug-report.yaml&title=")
            .contains("&version=1.2.3", "&steps=1.+Create+a+workflow%0A2.+Run+it", "&expected=", "&context=")
            .doesNotContain("jane");
    }

    @Test
    void testMcpReportTooLongForALinkKeepsOnlyTheTitleAndVersion() {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL);

        Map<String, ?> problemReport = call(
            reportProblemToolCallbackProvider.getLinkToolCallbacks(), "\u6f22".repeat(1000));

        assertThat(String.valueOf(problemReport.get("issueUrl")))
            .contains("&version=1.2.3")
            .doesNotContain("&description=");
        assertThat(String.valueOf(problemReport.get("nextStep"))).contains("paste");
    }

    @Test
    void testOffersNothingWithoutAGitHubIssuesUrl() {
        for (String reportBugUrl : List.of("", "https://support.example.com")) {
            ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(reportBugUrl);

            assertThat(reportProblemToolCallbackProvider.getToolCallbacks()).isEmpty();
            assertThat(reportProblemToolCallbackProvider.getLinkToolCallbacks()).isEmpty();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void testContributorOffersAnUnpinnedToolToTheAiHubOnly() {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL);
        ObjectProvider<ReportProblemToolCallbacks> reportProblemToolCallbacksProvider = mock(ObjectProvider.class);

        when(reportProblemToolCallbacksProvider.getIfAvailable()).thenReturn(reportProblemToolCallbackProvider);

        AgentToolCallbackContributor agentToolCallbackContributor =
            new ReportProblemAgentToolCallbackContributorConfiguration().reportProblemAgentToolCallbackContributor(
                reportProblemToolCallbacksProvider);

        for (AgentToolScope scope : List.of(AgentToolScope.AI_HUB, AgentToolScope.AI_HUB_ASK)) {
            assertThat(agentToolCallbackContributor.getToolCallbacks(scope))
                .singleElement()
                .satisfies(contributedToolCallback -> {
                    assertThat(contributedToolCallback.name()).isEqualTo("reportProblem");
                    assertThat(contributedToolCallback.pinned()).isFalse();
                    assertThat(contributedToolCallback.approvalRequired()).isFalse();
                });
        }

        assertThat(agentToolCallbackContributor.getToolCallbacks(AgentToolScope.WORKFLOW_BUILDER)).isEmpty();
    }

    private static Map<String, ?> call(List<ToolCallback> toolCallbacks, String request) {
        assertThat(toolCallbacks).hasSize(1);

        ToolCallback toolCallback = toolCallbacks.getFirst();

        String result = toolCallback.call(
            JsonUtils.write(
                Map.of(
                    "title", "Wrong column", "request", request, "actualResult", "Column A was used",
                    "expectedResult", "Column B", "stepsToReproduce", List.of("Create a workflow", "Run it"),
                    "toolNames", List.of("updateWorkflow"))),
            new ToolContext(
                AgentToolInvocationContext.builder()
                    .userId(1L)
                    .llmProvider("OPENAI")
                    .llmModel("gpt-test")
                    .build()
                    .toToolContext()));

        return JsonUtils.readMap(result);
    }

    @SuppressWarnings("unchecked")
    private static ReportProblemToolCallbackProvider createProvider(String reportBugUrl) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.setEdition(ApplicationProperties.Edition.CE);

        Properties properties = new Properties();

        properties.setProperty("image.version", "1.2.3");

        ObjectProvider<BuildProperties> buildPropertiesProvider = mock(ObjectProvider.class);

        when(buildPropertiesProvider.getIfAvailable()).thenReturn(new BuildProperties(properties));

        return new ReportProblemToolCallbackProvider(applicationProperties, buildPropertiesProvider, reportBugUrl);
    }
}
