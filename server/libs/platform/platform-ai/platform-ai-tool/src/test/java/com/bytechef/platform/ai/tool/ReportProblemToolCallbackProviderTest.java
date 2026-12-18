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
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

        Map<String, ?> problemReport = call(reportProblemToolCallbackProvider.getToolCallbacks(), createArguments());

        assertThat(problemReport).containsOnlyKeys(
            "kind", "title", "description", "stepsToReproduce", "expectedResult", "additionalContext", "version",
            "operatingSystem", "issueUrl", "nextStep");
        assertThat(problemReport.get("kind")).isEqualTo("problem-report");
        assertThat(problemReport.get("issueUrl")).isNull();
        assertThat(problemReport.get("version")).isEqualTo("1.2.3");
        assertThat(problemReport.get("stepsToReproduce")).isEqualTo("1. Create a workflow\n2. Run it");
        assertThat(problemReport.get("additionalContext"))
            .isEqualTo("Edition: CE\nAI model: Open AI / gpt-test\nTools: updateWorkflow");
    }

    @Test
    void testReportCarriesNoPrivateDataFromAnyField() {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL);

        Map<String, Object> arguments = Map.of(
            "title", "Wrong a1@acme.com", "request", "Use a2@acme.com", "actualResult", "Got a3@acme.com",
            "expectedResult", "Want a4@acme.com", "stepsToReproduce", List.of("Open a5@acme.com"),
            "toolNames", List.of("a6@acme.com"), "componentNames", List.of("a7@acme.com"), "errorType",
            "a8@acme.com");

        for (List<ToolCallback> toolCallbacks : List.of(
            reportProblemToolCallbackProvider.getToolCallbacks(),
            reportProblemToolCallbackProvider.getLinkToolCallbacks())) {

            Map<String, ?> problemReport = call(toolCallbacks, arguments);

            assertThat(String.valueOf(problemReport)).contains("[email removed]")
                .doesNotContain("acme");
        }
    }

    @Test
    void testMcpReportCarriesAFilledInLink() throws IOException {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL + "/");

        Map<String, ?> problemReport = call(
            reportProblemToolCallbackProvider.getLinkToolCallbacks(), createArguments());

        String issueUrl = String.valueOf(problemReport.get("issueUrl"));

        assertThat(issueUrl).startsWith(REPORT_BUG_URL + "/new?");

        Map<String, String> parameters = toParameters(issueUrl);

        assertThat(parameters).containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "template", "bug-report.yaml", "title", "[bug]: Wrong column", "version", "1.2.3", "os",
                String.valueOf(problemReport.get("operatingSystem")), "description",
                "Request: Insert a row\n\nResult: Column A was used", "steps", "1. Create a workflow\n2. Run it",
                "expected", "Column B", "context",
                "Edition: CE\nAI model: Open AI / gpt-test\nTools: updateWorkflow"));

        String issueForm = Files.readString(findIssueForm());

        for (String name : parameters.keySet()) {
            if (!name.equals("template") && !name.equals("title")) {
                assertThat(issueForm).contains("id: " + name + "\n");
            }
        }
    }

    @Test
    void testMcpReportTooLongForALinkKeepsOnlyTheTitleVersionAndOperatingSystem() {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL);

        Map<String, Object> arguments = createArguments();

        arguments.put("request", "\u6f22".repeat(1000));

        Map<String, ?> problemReport = call(reportProblemToolCallbackProvider.getLinkToolCallbacks(), arguments);

        assertThat(toParameters(String.valueOf(problemReport.get("issueUrl"))))
            .containsOnlyKeys("template", "title", "version", "os");
        assertThat(String.valueOf(problemReport.get("description"))).contains("\u6f22".repeat(1000));
        assertThat(String.valueOf(problemReport.get("nextStep"))).contains("paste");
    }

    @Test
    void testTellsWhichFieldsWereCutOff() {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL);

        Map<String, Object> arguments = createArguments();

        arguments.put("title", " ");
        arguments.put("stepsToReproduce", List.of("x ".repeat(600)));

        Map<String, ?> problemReport = call(reportProblemToolCallbackProvider.getToolCallbacks(), arguments);

        assertThat(problemReport.get("title")).isEqualTo("Wrong result");
        assertThat(String.valueOf(problemReport.get("stepsToReproduce"))).hasSize(1000);
        assertThat(String.valueOf(problemReport.get("nextStep"))).endsWith("complete them: stepsToReproduce.");
    }

    @ParameterizedTest
    @CsvSource({
        "ai.provider.anthropic, claude-haiku-4-5-20251001, Anthropic / claude-haiku-4-5-20251001",
        "ollama, acme-support, Ollama / custom model", "azureOpenAi, acme-gpt, Azure Open AI / custom model",
        "openAi, ft:gpt-4o:acme::1, Open AI / custom model", "acmeGateway, acme-gpt, custom model"
    })
    void testReportNamesNoModelThatTheCustomerNamed(String llmProvider, String llmModel, String expectedModel) {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL);

        Map<String, ?> problemReport = call(
            reportProblemToolCallbackProvider.getToolCallbacks(), createArguments(),
            createToolContext(llmProvider, llmModel));

        assertThat(String.valueOf(problemReport.get("additionalContext")))
            .contains("AI model: " + expectedModel + "\n");
    }

    @Test
    void testMcpReportNeedsNoAgentContext() {
        ReportProblemToolCallbackProvider reportProblemToolCallbackProvider = createProvider(REPORT_BUG_URL);

        Map<String, ?> problemReport = call(
            reportProblemToolCallbackProvider.getLinkToolCallbacks(), createArguments(),
            new ToolContext(Map.of("exchange", "mcp")));

        assertThat(problemReport.get("additionalContext")).isEqualTo("Edition: CE\nTools: updateWorkflow");
    }

    @Test
    void testOffersNothingWithoutAGitHubIssuesUrl() {
        for (String reportBugUrl : List.of(
            "", "https://support.example.com", "https://github.com/acme", "https://github.com/acme/app/issues/new")) {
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

        Set<AgentToolScope> otherScopes = EnumSet.complementOf(
            EnumSet.of(AgentToolScope.AI_HUB, AgentToolScope.AI_HUB_ASK));

        for (AgentToolScope scope : otherScopes) {
            assertThat(agentToolCallbackContributor.getToolCallbacks(scope)).isEmpty();
        }
    }

    private static Map<String, ?> call(List<ToolCallback> toolCallbacks, Map<String, Object> arguments) {
        return call(toolCallbacks, arguments, createToolContext("openAi", "gpt-test"));
    }

    private static Map<String, ?> call(
        List<ToolCallback> toolCallbacks, Map<String, Object> arguments, ToolContext toolContext) {

        assertThat(toolCallbacks).hasSize(1);

        ToolCallback toolCallback = toolCallbacks.getFirst();

        return JsonUtils.readMap(toolCallback.call(JsonUtils.write(arguments), toolContext));
    }

    private static Map<String, Object> createArguments() {
        return new HashMap<>(
            Map.of(
                "title", "Wrong column", "request", "Insert a row", "actualResult", "Column A was used",
                "expectedResult", "Column B", "stepsToReproduce", List.of("Create a workflow", "Run it"),
                "toolNames", List.of("updateWorkflow")));
    }

    private static ToolContext createToolContext(String llmProvider, String llmModel) {
        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .userId(1L)
            .llmProvider(llmProvider)
            .llmModel(llmModel)
            .build();

        return new ToolContext(agentToolInvocationContext.toToolContext());
    }

    private static Path findIssueForm() {
        Path directory = Path.of("")
            .toAbsolutePath();

        while (directory != null) {
            Path issueForm = directory.resolve(".github/ISSUE_TEMPLATE/bug-report.yaml");

            if (Files.exists(issueForm)) {
                return issueForm;
            }

            directory = directory.getParent();
        }

        throw new IllegalStateException("The GitHub issue form was not found");
    }

    private static Map<String, String> toParameters(String issueUrl) {
        Map<String, String> parameters = new HashMap<>();

        for (String parameter : StringUtils.split(StringUtils.substringAfter(issueUrl, "?"), '&')) {
            parameters.put(
                StringUtils.substringBefore(parameter, "="),
                URLDecoder.decode(StringUtils.substringAfter(parameter, "="), StandardCharsets.UTF_8));
        }

        return parameters;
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
