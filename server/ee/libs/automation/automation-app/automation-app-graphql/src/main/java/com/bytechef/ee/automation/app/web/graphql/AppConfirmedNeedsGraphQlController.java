/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppConfirmedNeedsFacade;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class AppConfirmedNeedsGraphQlController {

    private final AppConfirmedNeedsFacade appConfirmedNeedsFacade;

    @SuppressFBWarnings("EI")
    AppConfirmedNeedsGraphQlController(AppConfirmedNeedsFacade appConfirmedNeedsFacade) {
        this.appConfirmedNeedsFacade = appConfirmedNeedsFacade;
    }

    @QueryMapping
    public AppConfirmedNeedsResponse appConfirmedNeeds(@Argument long appInstanceId) {
        return toResponse(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId));
    }

    @QueryMapping
    public List<AppMissingNeedResponse> appMissingNeeds(@Argument long appInstanceId, @Argument int projectVersion) {
        return appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, projectVersion)
            .stream()
            .map(AppConfirmedNeedsGraphQlController::toResponse)
            .toList();
    }

    @MutationMapping
    public AppConfirmedNeedsResponse confirmAppNeeds(
        @Argument long appInstanceId, @Argument int projectVersion, @Argument AppNeedChoicesInput choices) {

        return toResponse(appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, toNeedChoices(choices)));
    }

    @MutationMapping
    public AppConfirmedNeedsResponse withdrawAppNeed(
        @Argument long appInstanceId, @Argument AppNeedKind kind, @Argument String key, @Argument String needHash) {

        return toResponse(appConfirmedNeedsFacade.withdraw(appInstanceId, kind.getValue(), key, needHash));
    }

    static AppNeedChoices toNeedChoices(AppNeedChoicesInput choices) {
        return new AppNeedChoices(
            toMap(choices.tables()), toMap(choices.connections()), toMap(choices.projectDeployments()),
            toMap(choices.apiCollections()), toMap(choices.agents()));
    }

    static AppConfirmedNeedsResponse toResponse(ConfirmedNeedsDTO confirmedNeeds) {
        return new AppConfirmedNeedsResponse(
            confirmedNeeds.appInstanceId(),
            confirmedNeeds.needs()
                .stream()
                .map(AppConfirmedNeedsGraphQlController::toResponse)
                .toList());
    }

    private static Map<String, Long> toMap(@Nullable List<AppNeedChoiceInput> choices) {
        Map<String, Long> choiceIds = new LinkedHashMap<>();

        if (choices == null) {
            return choiceIds;
        }

        for (AppNeedChoiceInput choice : choices) {
            if (choiceIds.put(choice.key(), choice.id()) != null) {
                throw new ConfigurationException(
                    "The key '%s' is listed more than once".formatted(choice.key()),
                    AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS);
            }
        }

        return choiceIds;
    }

    private static AppConfirmedNeedResponse toResponse(ConfirmedNeedDTO confirmedNeed) {
        return new AppConfirmedNeedResponse(
            AppNeedKind.of(confirmedNeed.kind()), confirmedNeed.key(), confirmedNeed.needHash(), confirmedNeed.need(),
            confirmedNeed.fillingId(), confirmedNeed.usedByLiveVersion(), confirmedNeed.coveredByOtherRow(),
            confirmedNeed.movedLinkColumns(), confirmedNeed.liveNeeds());
    }

    private static AppMissingNeedResponse toResponse(MissingNeedDTO missingNeed) {
        return new AppMissingNeedResponse(
            AppNeedKind.of(missingNeed.kind()), missingNeed.key(), missingNeed.needHash(), missingNeed.need(),
            missingNeed.label(), missingNeed.linkColumn());
    }

    @SuppressFBWarnings("EI")
    public record AppConfirmedNeedResponse(
        AppNeedKind kind, String key, String needHash, Map<String, ?> need, @Nullable Long fillingId,
        boolean usedByLiveVersion, boolean coveredByOtherRow, List<String> movedLinkColumns,
        List<Map<String, ?>> liveNeeds) {
    }

    @SuppressFBWarnings("EI")
    public record AppConfirmedNeedsResponse(long appInstanceId, List<AppConfirmedNeedResponse> needs) {
    }

    @SuppressFBWarnings("EI")
    public record AppMissingNeedResponse(
        AppNeedKind kind, String key, String needHash, Map<String, ?> need, String label,
        @Nullable String linkColumn) {
    }

    public record AppNeedChoiceInput(String key, long id) {
    }

    @SuppressFBWarnings("EI")
    public record AppNeedChoicesInput(
        @Nullable List<AppNeedChoiceInput> tables, @Nullable List<AppNeedChoiceInput> connections,
        @Nullable List<AppNeedChoiceInput> projectDeployments, @Nullable List<AppNeedChoiceInput> apiCollections,
        @Nullable List<AppNeedChoiceInput> agents) {
    }

    public enum AppNeedKind {

        AGENT("agent"), API_COLLECTION("apiCollection"), CONNECTION("connection"), TABLE("table"),
        WORKFLOW("workflow");

        private final String value;

        AppNeedKind(String value) {
            this.value = value;
        }

        static AppNeedKind of(String value) {
            for (AppNeedKind appNeedKind : values()) {
                if (appNeedKind.value.equals(value)) {
                    return appNeedKind;
                }
            }

            throw new IllegalArgumentException("Unknown kind of need " + value);
        }

        String getValue() {
            return value;
        }
    }
}
