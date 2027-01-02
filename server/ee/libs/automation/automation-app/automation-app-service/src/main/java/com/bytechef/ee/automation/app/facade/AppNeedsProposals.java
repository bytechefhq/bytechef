/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppNeedsProposal;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppPreviewChoices;
import com.bytechef.ee.automation.app.service.AppNeedsProposalService;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AppNeedsProposals {

    private static final Logger log = LoggerFactory.getLogger(AppNeedsProposals.class);

    private final AppNeedsProposalService appNeedsProposalService;
    private final AppPreviewFacade appPreviewFacade;

    @SuppressFBWarnings("EI")
    AppNeedsProposals(AppNeedsProposalService appNeedsProposalService, AppPreviewFacade appPreviewFacade) {
        this.appNeedsProposalService = appNeedsProposalService;
        this.appPreviewFacade = appPreviewFacade;
    }

    void delete(long appId) {
        appNeedsProposalService.deleteAppNeedsProposal(appId);
    }

    Optional<AppNeedsProposal> fetchWaiting(App app) {
        if (app.areNeedsAccepted()) {
            return Optional.empty();
        }

        String needsSha256 = AppNeedRules.hashWithSchemas(app.getNeeds());

        return appNeedsProposalService.fetchAppNeedsProposal(app.getId())
            .filter(appNeedsProposal -> AppHashes.isEqual(appNeedsProposal.getNeedsHash(), needsSha256));
    }

    void fillPreview(App app, @Nullable ProposedChoices proposedChoices) {
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        if (proposedChoices == null || acceptedNeeds == null ||
            TransactionSynchronizationManager.isActualTransactionActive()) {

            return;
        }

        String acceptedNeedsSha256 = AppNeedRules.hash(acceptedNeeds);
        AppNeedChoices choices = toAcceptedChoices(proposedChoices, acceptedNeeds);
        Long workflowProjectDeploymentId = proposedChoices.workflowProjectDeploymentId();

        if (workflowProjectDeploymentId == null && choices.equals(AppNeedChoices.empty())) {
            return;
        }

        if (setChoices(app, choices, workflowProjectDeploymentId, acceptedNeedsSha256)) {
            return;
        }

        if (workflowProjectDeploymentId != null) {
            setChoices(app, AppNeedChoices.empty(), workflowProjectDeploymentId, acceptedNeedsSha256);
        }

        for (AppNeedChoices singleChoice : toSingleChoices(choices)) {
            setChoices(app, singleChoice, null, acceptedNeedsSha256);
        }
    }

    AppNeedsProposal replace(AppNeedsProposal appNeedsProposal) {
        return appNeedsProposalService.replace(appNeedsProposal);
    }

    private static <T> Map<String, Long> filterChoices(
        Map<String, Long> choices, Map<String, T> proposedNeeds, Map<String, T> acceptedNeeds,
        Function<T, String> hashNeed) {

        Map<String, Long> filteredChoices = new TreeMap<>();

        for (Map.Entry<String, Long> entry : choices.entrySet()) {
            T proposedNeed = proposedNeeds.get(entry.getKey());
            T acceptedNeed = acceptedNeeds.get(entry.getKey());

            if (proposedNeed != null && acceptedNeed != null &&
                AppHashes.isEqual(hashNeed.apply(proposedNeed), hashNeed.apply(acceptedNeed))) {

                filteredChoices.put(entry.getKey(), entry.getValue());
            }
        }

        return filteredChoices;
    }

    private boolean setChoices(
        App app, AppNeedChoices choices, @Nullable Long workflowProjectDeploymentId, String acceptedNeedsSha256) {

        try {
            appPreviewFacade.setChoices(
                app.getId(),
                new AppPreviewChoices(
                    choices, workflowProjectDeploymentId, workflowProjectDeploymentId == null, acceptedNeedsSha256));

            return true;
        } catch (RuntimeException exception) {
            log.warn("The proposed choices of app {} cannot fill its preview", app.getId(), exception);

            return false;
        }
    }

    private static AppNeedChoices toAcceptedChoices(ProposedChoices proposedChoices, AppNeeds acceptedNeeds) {
        AppNeedChoices choices = proposedChoices.choices();
        AppNeeds proposedNeeds = proposedChoices.needs();

        return new AppNeedChoices(
            filterChoices(choices.tableIds(), proposedNeeds.tables(), acceptedNeeds.tables(), AppNeedRules::hash),
            Map.of(),
            filterChoices(
                choices.projectDeploymentIds(), proposedNeeds.workflows(), acceptedNeeds.workflows(),
                AppNeedRules::hash),
            Map.of(),
            filterChoices(
                choices.agentProjectDeploymentIds(), proposedNeeds.agents(), acceptedNeeds.agents(),
                AppNeedRules::hash));
    }

    private static List<AppNeedChoices> toSingleChoices(AppNeedChoices choices) {
        List<AppNeedChoices> singleChoices = new ArrayList<>();
        Map<String, Long> tableIds = choices.tableIds();

        for (Map.Entry<String, Long> entry : tableIds.entrySet()) {
            singleChoices.add(
                new AppNeedChoices(Map.ofEntries(entry), Map.of(), Map.of(), Map.of(), Map.of()));
        }

        Map<String, Long> projectDeploymentIds = choices.projectDeploymentIds();

        for (Map.Entry<String, Long> entry : projectDeploymentIds.entrySet()) {
            singleChoices.add(
                new AppNeedChoices(Map.of(), Map.of(), Map.ofEntries(entry), Map.of(), Map.of()));
        }

        Map<String, Long> agentProjectDeploymentIds = choices.agentProjectDeploymentIds();

        for (Map.Entry<String, Long> entry : agentProjectDeploymentIds.entrySet()) {
            singleChoices.add(
                new AppNeedChoices(Map.of(), Map.of(), Map.of(), Map.of(), Map.ofEntries(entry)));
        }

        return singleChoices;
    }

    record ProposedChoices(
        AppNeeds needs, AppNeedChoices choices, @Nullable Long workflowProjectDeploymentId) {

        static ProposedChoices of(App app, AppNeedsProposal appNeedsProposal) {
            return new ProposedChoices(
                app.getNeeds(), appNeedsProposal.getChoices(), appNeedsProposal.getWorkflowProjectDeploymentId());
        }
    }
}
