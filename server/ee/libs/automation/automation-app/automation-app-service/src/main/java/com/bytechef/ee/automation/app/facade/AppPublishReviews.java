/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowCheck;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO.State;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.ee.automation.app.workflow.AppWorkflowSchemas;
import com.bytechef.exception.ConfigurationException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppPublishReviews {

    private final ByteChefAppDraftFiles byteChefAppDraftFiles;
    private final CallableWorkflowChecker callableWorkflowChecker;
    private final ProjectWorkflowService projectWorkflowService;

    AppPublishReviews(
        ByteChefAppDraftFiles byteChefAppDraftFiles, CallableWorkflowChecker callableWorkflowChecker,
        ProjectWorkflowService projectWorkflowService) {

        this.byteChefAppDraftFiles = byteChefAppDraftFiles;
        this.callableWorkflowChecker = callableWorkflowChecker;
        this.projectWorkflowService = projectWorkflowService;
    }

    static String getUnreadHint(List<String> unmanagedAppNames) {
        if (unmanagedAppNames.isEmpty()) {
            return "Publish the project from Studio or the chat, where a person reads the source and confirms it";
        }

        String message = "Confirming it needs the permission to manage the app in the Development environment, " +
            "which you do not have for: %s. Somebody who has it and may publish the project can do it from Studio " +
            "or the chat";

        return message.formatted(String.join(", ", unmanagedAppNames));
    }

    static @Nullable String getUnreadKey(App app, AppNeeds acceptedNeeds) {
        if (!app.isSourceUnread()) {
            return null;
        }

        String acceptedContentHash = getAcceptedContentHash(app, AppNeedRules.hashWithSchemas(acceptedNeeds));

        return "app:%s:unread:%s".formatted(app.getUuid(), acceptedContentHash);
    }

    List<AppPublishReviewDTO> review(Project project, List<App> apps) {
        List<AppPublishReviewDTO> appPublishReviews = new ArrayList<>();

        for (App app : apps) {
            appPublishReviews.addAll(review(project, app));
        }

        return appPublishReviews;
    }

    private List<AppPublishReviewDTO> review(Project project, App app) {
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        if (acceptedNeeds == null || !app.hasAcceptedContent()) {
            AppPublishReviewDTO leftOutReview = new AppPublishReviewDTO(
                app.getId(), app.getName(), State.LEFT_OUT, null, null, null, false, null);

            return List.of(leftOutReview);
        }

        List<AppPublishReviewDTO> appPublishReviews = new ArrayList<>();

        String needsSha256 = AppNeedRules.hash(acceptedNeeds);
        String acceptedContentHash = getAcceptedContentHash(app, needsSha256);
        List<String> changedParts = getChangedParts(app);

        if (!changedParts.isEmpty()) {
            appPublishReviews.add(
                newReview(
                    app, State.CHANGED, String.join(" and ", changedParts) + " changed since the app was accepted",
                    needsSha256, "app:%s:outdated:%s".formatted(app.getUuid(), acceptedContentHash)));
        }

        String unreadKey = getUnreadKey(app, acceptedNeeds);

        if (unreadKey != null) {
            appPublishReviews.add(
                newReview(
                    app, State.SOURCE_UNREAD, "Nobody has read the accepted source yet", needsSha256, unreadKey));
        }

        Set<String> checkedWorkflowUuids = new HashSet<>();
        Map<String, WorkflowNeed> workflowNeeds = new TreeMap<>(acceptedNeeds.workflows());

        for (Map.Entry<String, WorkflowNeed> entry : workflowNeeds.entrySet()) {
            WorkflowNeed workflowNeed = entry.getValue();

            String workflowUuid = workflowNeed.workflowUuid();

            if (!Objects.equals(String.valueOf(workflowNeed.projectUuid()), project.getUuid()) ||
                !checkedWorkflowUuids.add(workflowUuid)) {

                continue;
            }

            String problem = fetchWorkflowProblem(project, app, workflowUuid);

            if (problem != null) {
                appPublishReviews.add(
                    newReview(
                        app, State.WORKFLOW_MISSING,
                        "Workflow '%s' (%s) %s".formatted(entry.getKey(), workflowUuid, problem), needsSha256,
                        "app:%s:workflow:%s:%s".formatted(app.getUuid(), workflowUuid, acceptedContentHash)));
            }
        }

        Set<String> checkedAgentUuids = new HashSet<>();
        Map<String, AgentNeed> agentNeeds = new TreeMap<>(acceptedNeeds.agents());

        for (Map.Entry<String, AgentNeed> entry : agentNeeds.entrySet()) {
            AgentNeed agentNeed = entry.getValue();

            String workflowUuid = agentNeed.workflowUuid();

            if (!Objects.equals(String.valueOf(agentNeed.projectUuid()), project.getUuid()) ||
                !checkedAgentUuids.add(workflowUuid) || isAgentInDraft(project, workflowUuid)) {

                continue;
            }

            appPublishReviews.add(
                newReview(
                    app, State.AGENT_MISSING,
                    "Agent %s is not in the draft of the project".formatted(
                        AppNeedNormalizer.toAgentName(entry.getKey(), agentNeed)),
                    needsSha256, "app:%s:agent:%s:%s".formatted(app.getUuid(), workflowUuid, acceptedContentHash)));
        }

        if (appPublishReviews.isEmpty()) {
            appPublishReviews.add(newReview(app, State.PUBLISHED, null, needsSha256, null));
        }

        return appPublishReviews;
    }

    private boolean isAgentInDraft(Project project, String workflowUuid) {
        return projectWorkflowService
            .fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), workflowUuid)
            .filter(projectWorkflow -> projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT)
            .isPresent();
    }

    private @Nullable String fetchWorkflowProblem(Project project, App app, String workflowUuid) {
        Optional<ProjectWorkflow> projectWorkflow = projectWorkflowService.fetchProjectWorkflow(
            project.getId(), project.getLastProjectVersion(), workflowUuid);

        if (projectWorkflow.isEmpty()) {
            return "is not in the draft of the project";
        }

        ProjectWorkflow draftProjectWorkflow = projectWorkflow.get();

        CallableWorkflowCheck callableWorkflowCheck = callableWorkflowChecker.check(
            draftProjectWorkflow.getWorkflowId());

        if (!callableWorkflowCheck.callable()) {
            return "cannot be called: " + String.join(", ", callableWorkflowCheck.problems());
        }

        if (app.getKind() == AppKind.BYTECHEF) {
            try {
                AppWorkflowSchemas.checkClosedObjectSchema(
                    AppWorkflowSchemas.parse(callableWorkflowCheck.inputSchema()));
            } catch (ConfigurationException configurationException) {
                return "cannot be called: " + configurationException.getMessage();
            }
        }

        return null;
    }

    private List<String> getChangedParts(App app) {
        List<String> changedParts = new ArrayList<>();

        if (app.getKind() == AppKind.BYTECHEF && !byteChefAppDraftFiles.isAccepted(app)) {
            changedParts.add("The source");
        }

        if (!app.areNeedsAccepted()) {
            changedParts.add(changedParts.isEmpty() ? "The needs" : "the needs");
        }

        return changedParts;
    }

    private static String getAcceptedContentHash(App app, String needsSha256) {
        String acceptedContent = "%s|%s|%s|%s".formatted(
            app.getAcceptedSourceHash(), needsSha256, app.getAcceptedGitRef(), app.getAcceptedGitCommitSha());

        return AppHashes.toSha256(acceptedContent.getBytes(StandardCharsets.UTF_8));
    }

    private static AppPublishReviewDTO newReview(
        App app, State state, @Nullable String details, String needsSha256, @Nullable String contentKey) {

        return new AppPublishReviewDTO(
            app.getId(), app.getName(), state, details, app.getAcceptedSourceHash(), needsSha256,
            app.areNeedsAcceptedAfterSource(), contentKey);
    }
}
