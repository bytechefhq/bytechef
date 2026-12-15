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

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.platform.ai.llm.Provider;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * @author Ivica Cardic
 */
public class ReportProblemTools {

    private static final String DEFAULT_TITLE = "Wrong result";
    private static final String KIND = "problem-report";
    private static final int MAX_FIELD_LENGTH = 1000;
    private static final int MAX_ENCODED_LINK_LENGTH = 6500;
    private static final int MAX_TITLE_LENGTH = 120;
    private static final String NEXT_STEP_CARD =
        "The user now sees this report as an editable card and opens the GitHub form from it. Nothing has been " +
            "sent. Ask them in one sentence to check it for names, ids and private data, and do not repeat the " +
            "report.";
    private static final String NEXT_STEP_LINK =
        "Nothing has been sent. Show the user the full report and ask them to check it for names, ids and private " +
            "data before they open issueUrl. Tell them that opening it passes the text to GitHub, and that the " +
            "issue becomes public once they submit the form themselves. Never open or submit it for them.";
    private static final String NEXT_STEP_LINK_WITHOUT_REPORT =
        "Nothing has been sent. The report is too long for a link, so issueUrl opens a GitHub form with only the " +
            "title, the version and the operating system. Show the user the full report, ask them to check it for " +
            "names, ids and private data, and to paste each part into the matching field. Tell them that the issue " +
            "becomes public once they submit the form themselves. Never open or submit it for them.";
    private static final Set<Provider> PROVIDERS_WITH_CUSTOM_MODEL_NAMES = EnumSet.of(
        Provider.AZURE_OPEN_AI, Provider.OLLAMA);

    private final String edition;
    private final boolean linkReturned;
    private final String reportBugUrl;
    private final @Nullable String version;

    public ReportProblemTools(
        String edition, @Nullable String version, String reportBugUrl, boolean linkReturned) {

        this.edition = edition;
        this.linkReturned = linkReturned;
        this.reportBugUrl = reportBugUrl;
        this.version = version;
    }

    @Tool(
        description = "Draft a bug report about ByteChef for the user to review and file themselves as a PUBLIC " +
            "GitHub issue. Use it only when the user says that a result you or another ByteChef tool gave is wrong " +
            "and asks to report it, or agrees to when you offer. If you do not know what they expected, ask first. " +
            "It sends nothing. Write every field in general terms, in English, with made-up values such as " +
            "'a Slack channel' or 'Project A'. NEVER include the user's original words, chat history, workflow " +
            "inputs or outputs, file contents, connection details, keys, URLs, emails, ids, or the names of " +
            "people, companies, customers, projects, workflows or custom components. Names of built-in tools and " +
            "components are fine. Text over the stated lengths is cut off.")
    public ProblemReport reportProblem(
        @ToolParam(description = "Short summary of the problem, at most 120 characters") String title,
        @ToolParam(
            description = "What was asked for, reworded in general terms, at most 1000 characters") String request,
        @ToolParam(
            description = "What happened instead, in general terms, at most 1000 characters") String actualResult,
        @ToolParam(
            description = "What the correct result would have been, in general terms, at most 1000 characters") String expectedResult,
        @ToolParam(
            description = "The fewest steps that reproduce the problem from an empty project, with made-up values, " +
                "at most 1000 characters in total") //
        List<String> stepsToReproduce,
        @ToolParam(
            required = false,
            description = "Names of the built-in ByteChef tools that were involved. Leave out tools of custom " +
                "components, of API connectors and of the user's own workflows") //
        @Nullable List<String> toolNames,
        @ToolParam(
            required = false,
            description = "Names of the built-in components that were involved. Leave out custom components and " +
                "API connectors") //
        @Nullable List<String> componentNames,
        @ToolParam(
            required = false, description = "The type of the error, such as a class name, without its message") //
        @Nullable String errorType,
        ToolContext toolContext) {

        List<String> shortenedFields = new ArrayList<>();

        String redactedTitle = StringUtils.abbreviate(
            StringUtils.defaultIfBlank(StringUtils.normalizeSpace(ProblemReportRedactor.redact(title)), DEFAULT_TITLE),
            MAX_TITLE_LENGTH);
        String description = "Request: " + toField(request, "request", shortenedFields) + "\n\nResult: " +
            toField(actualResult, "actualResult", shortenedFields);
        String steps = toField(toNumberedSteps(stepsToReproduce), "stepsToReproduce", shortenedFields);
        String expected = toField(expectedResult, "expectedResult", shortenedFields);
        String additionalContext = toAdditionalContext(
            toolNames, componentNames, errorType, AgentToolInvocationContext.fromToolContext(toolContext));
        String reportedVersion = StringUtils.defaultIfBlank(version, "unknown");
        String operatingSystem = System.getProperty("os.name") + " " + System.getProperty("os.arch");

        String issueUrl = null;
        String nextStep = NEXT_STEP_CARD;

        if (linkReturned) {
            Map<String, String> parameters = new LinkedHashMap<>();

            parameters.put("title", "[bug]: " + redactedTitle);
            parameters.put("version", reportedVersion);
            parameters.put("os", operatingSystem);

            String shortIssueUrl = toIssueUrl(parameters);

            parameters.put("description", description);
            parameters.put("steps", steps);
            parameters.put("expected", expected);
            parameters.put("context", additionalContext);

            issueUrl = toIssueUrl(parameters);
            nextStep = NEXT_STEP_LINK;

            String encodedIssueUrl = URLEncoder.encode(issueUrl, StandardCharsets.UTF_8);

            if (encodedIssueUrl.length() > MAX_ENCODED_LINK_LENGTH) {
                issueUrl = shortIssueUrl;
                nextStep = NEXT_STEP_LINK_WITHOUT_REPORT;
            }
        }

        if (!shortenedFields.isEmpty()) {
            nextStep += " These fields were too long and their end was cut off, so tell the user to complete them: " +
                String.join(", ", shortenedFields) + ".";
        }

        return new ProblemReport(
            KIND, redactedTitle, description, steps, expected, additionalContext, reportedVersion, operatingSystem,
            issueUrl, nextStep);
    }

    private String toAdditionalContext(
        @Nullable List<String> toolNames, @Nullable List<String> componentNames, @Nullable String errorType,
        @Nullable AgentToolInvocationContext agentToolInvocationContext) {

        List<String> lines = new ArrayList<>();

        lines.add("Edition: " + edition);

        if (agentToolInvocationContext != null && agentToolInvocationContext.llmModel() != null) {
            lines.add(
                "AI model: " +
                    toModelName(agentToolInvocationContext.llmProvider(), agentToolInvocationContext.llmModel()));
        }

        if (toolNames != null && !toolNames.isEmpty()) {
            lines.add("Tools: " + toField(String.join(", ", toolNames)));
        }

        if (componentNames != null && !componentNames.isEmpty()) {
            lines.add("Components: " + toField(String.join(", ", componentNames)));
        }

        if (StringUtils.isNotBlank(errorType)) {
            lines.add("Error type: " + toField(errorType));
        }

        return String.join("\n", lines);
    }

    private static String toField(@Nullable String text) {
        return StringUtils.abbreviate(ProblemReportRedactor.redact(text), MAX_FIELD_LENGTH);
    }

    private static String toField(@Nullable String text, String name, List<String> shortenedFields) {
        String redactedText = ProblemReportRedactor.redact(text);

        if (redactedText.length() > MAX_FIELD_LENGTH) {
            shortenedFields.add(name);
        }

        return StringUtils.abbreviate(redactedText, MAX_FIELD_LENGTH);
    }

    private String toIssueUrl(Map<String, String> parameters) {
        return parameters.entrySet()
            .stream()
            .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
            .collect(Collectors.joining("&", reportBugUrl + "/new?template=bug-report.yaml&", ""));
    }

    private static String toModelName(@Nullable String llmProvider, String llmModel) {
        Provider provider = Provider.fetchByNameOrKey(llmProvider);

        if (provider == null) {
            return "custom model";
        }

        if (PROVIDERS_WITH_CUSTOM_MODEL_NAMES.contains(provider) || llmModel.contains(":")) {
            return provider.getLabel() + " / custom model";
        }

        return provider.getLabel() + " / " + llmModel;
    }

    private static String toNumberedSteps(@Nullable List<String> stepsToReproduce) {
        if (stepsToReproduce == null) {
            return "";
        }

        List<String> numberedSteps = new ArrayList<>();

        for (String step : stepsToReproduce) {
            numberedSteps.add((numberedSteps.size() + 1) + ". " + step);
        }

        return String.join("\n", numberedSteps);
    }

    public record ProblemReport(
        String kind, String title, String description, String stepsToReproduce, String expectedResult,
        String additionalContext, String version, String operatingSystem, @Nullable String issueUrl, String nextStep) {
    }
}
