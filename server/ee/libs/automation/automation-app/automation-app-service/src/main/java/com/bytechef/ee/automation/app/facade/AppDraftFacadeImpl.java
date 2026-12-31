/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppNeedsProposal;
import com.bytechef.ee.automation.app.dto.AppCommitDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppNeedsProposalDTO;
import com.bytechef.ee.automation.app.dto.AppNeedsUpdateDTO;
import com.bytechef.ee.automation.app.dto.ProposedAppNeeds;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppNeedsProposals.ProposedChoices;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppService.SourceAcceptance;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppDraftFacadeImpl implements AppDraftFacade {

    private static final Logger log = LoggerFactory.getLogger(AppDraftFacadeImpl.class);

    private final AppAuditPublisher appAuditPublisher;
    private final AppNeedNormalizer appNeedNormalizer;
    private final AppNeedsProposals appNeedsProposals;
    private final AppPreviews appPreviews;
    private final AppService appService;
    private final ByteChefAppSourceAcceptor byteChefAppSourceAcceptor;
    private final ByteChefAppSourceDraftReader byteChefAppSourceDraftReader;
    private final TransactionTemplate readTransactionTemplate;
    private final TransactionTemplate saveTransactionTemplate;

    @SuppressFBWarnings("EI")
    public AppDraftFacadeImpl(
        AppAuditPublisher appAuditPublisher, AppFileStorage appFileStorage, AppNeedsProposals appNeedsProposals,
        AppPreviews appPreviews, AppProjectAccess appProjectAccess, AppService appService,
        ObjectProvider<AssetFileFacade> assetFileFacadeProvider,
        CallableWorkflowChecker callableWorkflowChecker, PlatformTransactionManager platformTransactionManager,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.appAuditPublisher = appAuditPublisher;
        this.appNeedNormalizer = new AppNeedNormalizer(
            appProjectAccess, callableWorkflowChecker, projectService, projectWorkflowService, workflowService);
        this.appNeedsProposals = appNeedsProposals;
        this.appPreviews = appPreviews;
        this.appService = appService;
        this.byteChefAppSourceAcceptor = new ByteChefAppSourceAcceptor(
            appService, new ByteChefAppSourceFiles(appFileStorage));
        this.byteChefAppSourceDraftReader = new ByteChefAppSourceDraftReader(assetFileFacadeProvider);
        this.readTransactionTemplate = new TransactionTemplate(platformTransactionManager);

        this.readTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        this.saveTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.SUPPORTS)
    public AppDraftDTO accept(
        long appId, @Nullable String sourceSha256, @Nullable String acceptedSourceSha256, String needsSha256) {

        AcceptedDraft acceptedDraft = saveTransactionTemplate.execute(
            transactionStatus -> acceptDraft(appId, sourceSha256, acceptedSourceSha256, needsSha256));

        App acceptedApp = acceptedDraft.app();

        appNeedsProposals.fillPreview(acceptedApp, acceptedDraft.proposedChoices());

        return AppDraftDTO.of(acceptedApp, null, sourceSha256, sourceSha256 != null);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.SUPPORTS)
    public AppDraftDTO discardProposal(long appId, String expectedNeedsSha256) {
        App updatedApp = saveTransactionTemplate.execute(
            transactionStatus -> discardWaitingProposal(appId, expectedNeedsSha256));

        return toAppDraftDTO(updatedApp);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AppDraftDTO getDraft(long appId) {
        App app = appService.getApp(appId);

        AppDraftChecks.checkInDraft(app);

        return toAppDraftDTO(app);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.SUPPORTS)
    public AppDraftDTO proposeNeeds(long appId, ProposedAppNeeds proposedNeeds, String expectedNeedsSha256) {
        App updatedApp = saveTransactionTemplate.execute(
            transactionStatus -> saveProposal(appId, proposedNeeds, expectedNeedsSha256));

        return toAppDraftDTO(updatedApp);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_DEPLOY', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppCommitDTO setCommit(long appId, @Nullable String gitRef, String gitCommitSha) {
        App app = lockAppInDraft(appId);

        AppInstanceByteChefRules.checkGitCommit(app);

        String normalizedGitCommitSha = AppGitCommits.normalize(gitCommitSha);

        String normalizedGitRef = gitRef == null ? app.getGitRef() : StringUtils.trimToNull(gitRef);

        App updatedApp = appService.updateGitCommit(appId, normalizedGitRef, normalizedGitCommitSha);

        Map<String, Object> data = new HashMap<>();

        data.put("gitCommitSha", normalizedGitCommitSha);

        if (normalizedGitRef != null) {
            data.put("gitRef", normalizedGitRef);
        }

        appAuditPublisher.publish(AppAuditEvent.APP_DRAFT_COMMIT_SET, appId, data);

        return AppCommitDTO.of(updatedApp);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.SUPPORTS)
    public AppDraftDTO updateNeeds(long appId, AppNeeds needs) {
        return updateNeedsAndReadDraft(appId, needs, NeedsAcceptance.ACCEPT, null);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.SUPPORTS)
    public AppDraftDTO updateNeeds(long appId, AppNeeds needs, NeedsAcceptance needsAcceptance) {
        return updateNeedsAndReadDraft(appId, needs, needsAcceptance, null);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.SUPPORTS)
    public AppDraftDTO updateNeeds(long appId, AppNeeds needs, String expectedNeedsSha256) {
        return updateNeedsAndReadDraft(appId, needs, NeedsAcceptance.ACCEPT, expectedNeedsSha256);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.SUPPORTS)
    public AppNeedsUpdateDTO updateNeeds(
        long appId, AppNeeds needs, NeedsAcceptance needsAcceptance, boolean keepAgents) {

        App updatedApp = updateNeedsAndFillPreview(appId, needs, needsAcceptance, keepAgents, null);

        AppNeeds updatedNeeds = updatedApp.getNeeds();

        Map<String, AgentNeed> keptAgents = keepAgents ? new TreeMap<>(updatedNeeds.agents()) : Map.of();

        return new AppNeedsUpdateDTO(toAppDraftDTO(updatedApp), List.copyOf(keptAgents.keySet()));
    }

    private AcceptedDraft acceptDraft(
        long appId, @Nullable String sourceSha256, @Nullable String acceptedSourceSha256, String needsSha256) {

        App app = lockAppInDraft(appId);

        Map<String, Object> data = new HashMap<>();

        data.put("needsSha256", AppNeedRules.hash(app.getNeeds()));

        if (app.getKind() == AppKind.STANDALONE) {
            if (sourceSha256 != null || acceptedSourceSha256 != null) {
                AppInstanceByteChefRules.checkSource(app);
            }

            checkNeedsUnchanged(app, needsSha256, AppErrorType.SOURCE_CHANGED);
        } else {
            long assetFileId = getSourceAssetFileId(app);

            checkAcceptedSourceUnchanged(app, acceptedSourceSha256);

            AssetFile assetFile = byteChefAppSourceDraftReader.getAssetFile(app, assetFileId);
            ByteChefAppSourceContent content = readUnchangedContent(app, assetFile, assetFileId, sourceSha256);

            checkNeedsUnchanged(app, needsSha256, AppErrorType.SOURCE_CHANGED);
            byteChefAppSourceAcceptor.accept(app, assetFile, content, SourceAcceptance.REVIEWED);

            data.put("assetFileId", assetFileId);
            data.put("sha256", content.getSha256());
        }

        ProposedChoices proposedChoices = fetchProposedChoices(app);

        appNeedsProposals.delete(appId);

        App acceptedApp = appService.acceptNeeds(appId);

        appPreviews.synchronize(acceptedApp);

        appAuditPublisher.publish(AppAuditEvent.APP_DRAFT_ACCEPTED, appId, data);

        return new AcceptedDraft(acceptedApp, proposedChoices);
    }

    private static void checkAcceptedSourceUnchanged(App app, @Nullable String acceptedSourceSha256) {
        if (!Objects.equals(app.getAcceptedSourceHash(), acceptedSourceSha256)) {
            throw new ConfigurationException(
                "The accepted source of app %s changed since the draft was reviewed".formatted(app.getId()),
                AppErrorType.SOURCE_CHANGED);
        }
    }

    private static void checkNeedsUnchanged(App app, String needsSha256, AppErrorType appErrorType) {
        if (!AppHashes.isEqual(AppNeedRules.hashWithSchemas(app.getNeeds()), needsSha256)) {
            throw new ConfigurationException(
                "The needs of app %s changed since they were reviewed".formatted(app.getId()), appErrorType);
        }
    }

    private App discardWaitingProposal(long appId, String expectedNeedsSha256) {
        App app = lockAppInDraft(appId);

        checkNeedsUnchanged(app, expectedNeedsSha256, AppErrorType.APP_NEEDS_CHANGED);

        Optional<AppNeedsProposal> waitingProposal = appNeedsProposals.fetchWaiting(app);

        if (waitingProposal.isEmpty()) {
            throw new ConfigurationException(
                "No proposal of needs waits in app %s".formatted(appId), AppErrorType.APP_NEEDS_CHANGED);
        }

        return discardWaitingProposal(app);
    }

    private App discardWaitingProposal(App app) {
        long appId = app.getId();
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();
        String needsSha256 = AppNeedRules.hashWithSchemas(app.getNeeds());

        App updatedApp = appService.updateNeeds(appId, acceptedNeeds == null ? AppNeeds.empty() : acceptedNeeds);

        appNeedsProposals.delete(appId);

        appAuditPublisher.publish(
            AppAuditEvent.APP_NEEDS_PROPOSAL_DISCARDED, appId, Map.of("needsSha256", needsSha256));

        return updatedApp;
    }

    private DraftSource fetchDraftSource(App app) {
        Long assetFileId = app.getSourceAssetFileId();

        if (assetFileId == null) {
            return DraftSource.UNKNOWN;
        }

        try {
            return readTransactionTemplate.execute(transactionStatus -> readDraftSource(app, assetFileId));
        } catch (AccessDeniedException | ConfigurationException | FileStorageException
            | UncheckedIOException exception) {

            Class<?> exceptionClass = exception.getClass();

            log.warn("The source draft of app {} cannot be read ({})", app.getId(), exceptionClass.getName());

            return DraftSource.UNKNOWN;
        }
    }

    private @Nullable ProposedChoices fetchProposedChoices(App app) {
        return appNeedsProposals.fetchWaiting(app)
            .map(appNeedsProposal -> ProposedChoices.of(app, appNeedsProposal))
            .orElse(null);
    }

    private DraftSource readDraftSource(App app, long assetFileId) {
        AssetFile assetFile = byteChefAppSourceDraftReader.getAssetFile(app, assetFileId);

        if (ByteChefAppSourceContent.isTooLarge(assetFile.getSizeBytes())) {
            return DraftSource.UNKNOWN;
        }

        ByteChefAppSourceContent content = byteChefAppSourceDraftReader.readContent(assetFile, assetFileId);

        String sha256 = content.getSha256();

        boolean accepted = AppHashes.isEqual(sha256, app.getAcceptedSourceHash()) &&
            ByteChefAppDraftFiles.isAccepted(app, assetFile);

        return new DraftSource(sha256, accepted);
    }

    private static long getSourceAssetFileId(App app) {
        Long assetFileId = app.getSourceAssetFileId();

        if (assetFileId == null) {
            throw new ConfigurationException(
                "App %s has no source draft".formatted(app.getId()), AppErrorType.SOURCE_FILE_NOT_FOUND);
        }

        return assetFileId;
    }

    private App lockAppInDraft(long appId) {
        appService.lockApp(appId);

        App app = appService.getApp(appId);

        AppDraftChecks.checkInDraft(app);

        return app;
    }

    private ByteChefAppSourceContent readUnchangedContent(
        App app, AssetFile assetFile, long assetFileId, @Nullable String sourceSha256) {

        ByteChefAppSourceContent content = byteChefAppSourceDraftReader.readContent(assetFile, assetFileId);

        content.checkValid();

        if (sourceSha256 == null || !content.hasSha256(sourceSha256)) {
            throw new ConfigurationException(
                "The source draft of app %s changed since it was reviewed".formatted(app.getId()),
                AppErrorType.SOURCE_CHANGED);
        }

        return content;
    }

    private AcceptedDraft saveNeeds(
        long appId, AppNeeds needs, NeedsAcceptance needsAcceptance, boolean keepAgents,
        @Nullable String expectedNeedsSha256) {

        App app = lockAppInDraft(appId);

        if (expectedNeedsSha256 != null) {
            checkNeedsUnchanged(app, expectedNeedsSha256, AppErrorType.APP_NEEDS_CHANGED);
        }

        ProposedChoices proposedChoices = fetchProposedChoices(app);

        appNeedsProposals.delete(appId);

        AppNeeds newNeeds = keepAgents ? withAgents(needs, Map.of()) : needs;

        AppNeeds normalizedNeeds = needsAcceptance == NeedsAcceptance.ACCEPT_KEEPING_REMOVED_WORKFLOWS
            ? appNeedNormalizer.normalizeKeepingRemoved(app, newNeeds) : appNeedNormalizer.normalize(app, newNeeds);

        if (keepAgents) {
            AppNeeds storedNeeds = app.getNeeds();

            normalizedNeeds = withAgents(normalizedNeeds, storedNeeds.agents());
        }

        App updatedApp = appService.updateNeeds(appId, normalizedNeeds);

        boolean accepted = needsAcceptance != NeedsAcceptance.LEAVE_UNACCEPTED;

        if (accepted) {
            updatedApp = appService.acceptNeeds(appId);
        }

        appPreviews.synchronize(updatedApp);

        appAuditPublisher.publish(
            AppAuditEvent.APP_DRAFT_NEEDS_UPDATED, appId,
            Map.of("accepted", accepted, "needsSha256", AppNeedRules.hash(updatedApp.getNeeds())));

        return new AcceptedDraft(updatedApp, accepted ? proposedChoices : null);
    }

    private App saveProposal(long appId, ProposedAppNeeds proposedNeeds, String expectedNeedsSha256) {
        App app = lockAppInDraft(appId);

        AppNeeds currentNeeds = app.getNeeds();
        boolean needsAccepted = app.areNeedsAccepted();
        Optional<AppNeedsProposal> waitingProposal = appNeedsProposals.fetchWaiting(app);

        if (!needsAccepted && waitingProposal.isEmpty() &&
            (app.getAcceptedNeeds() != null || !currentNeeds.equals(AppNeeds.empty()))) {

            throw new ConfigurationException(
                "A person or a tool changed the needs of app %s and nobody accepted them".formatted(appId),
                AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        }

        checkNeedsUnchanged(app, expectedNeedsSha256, AppErrorType.APP_NEEDS_CHANGED);

        AppNeeds normalizedNeeds = appNeedNormalizer.normalize(app, proposedNeeds.needs());

        String needsSha256 = AppNeedRules.hashWithSchemas(normalizedNeeds);
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        if (waitingProposal.isPresent() && acceptedNeeds != null &&
            AppHashes.isEqual(AppNeedRules.hashWithSchemas(acceptedNeeds), needsSha256)) {

            return discardWaitingProposal(app);
        }

        if ((needsAccepted || waitingProposal.isPresent()) &&
            AppHashes.isEqual(AppNeedRules.hashWithSchemas(currentNeeds), needsSha256)) {

            throw new ConfigurationException(
                ("App %s has these needs already. Which table or deployment fills a need is chosen in ByteChef, on the "
                    +
                    "Preview tab of the app").formatted(appId),
                AppErrorType.APP_NEEDS_INVALID);
        }

        App updatedApp = appService.proposeNeeds(appId, normalizedNeeds);

        appNeedsProposals.replace(
            new AppNeedsProposal(
                appId, needsSha256, JsonUtils.write(proposedNeeds.plan()), proposedNeeds.choices(),
                proposedNeeds.workflowProjectDeploymentId()));

        appAuditPublisher.publish(
            AppAuditEvent.APP_NEEDS_PROPOSED, appId,
            Map.of("needsSha256", needsSha256, "replaced", waitingProposal.isPresent()));

        return updatedApp;
    }

    private AppDraftDTO toAppDraftDTO(App app) {
        DraftSource draftSource = fetchDraftSource(app);

        return AppDraftDTO.of(
            app, appNeedsProposals.fetchWaiting(app)
                .map(AppNeedsProposalDTO::of)
                .orElse(null),
            draftSource.sha256(), draftSource.accepted());
    }

    private App updateNeedsAndFillPreview(
        long appId, AppNeeds needs, NeedsAcceptance needsAcceptance, boolean keepAgents,
        @Nullable String expectedNeedsSha256) {

        AcceptedDraft savedDraft = saveTransactionTemplate.execute(
            transactionStatus -> saveNeeds(appId, needs, needsAcceptance, keepAgents, expectedNeedsSha256));

        App savedApp = savedDraft.app();

        appNeedsProposals.fillPreview(savedApp, savedDraft.proposedChoices());

        return savedApp;
    }

    private AppDraftDTO updateNeedsAndReadDraft(
        long appId, AppNeeds needs, NeedsAcceptance needsAcceptance, @Nullable String expectedNeedsSha256) {

        App updatedApp = updateNeedsAndFillPreview(appId, needs, needsAcceptance, false, expectedNeedsSha256);

        return toAppDraftDTO(updatedApp);
    }

    private static AppNeeds withAgents(AppNeeds needs, Map<String, AgentNeed> agents) {
        return new AppNeeds(
            needs.workflows(), needs.tables(), needs.connections(), needs.apiCollections(), agents);
    }

    private record AcceptedDraft(App app, @Nullable ProposedChoices proposedChoices) {
    }

    private record DraftSource(@Nullable String sha256, boolean accepted) {

        private static final DraftSource UNKNOWN = new DraftSource(null, false);
    }
}
