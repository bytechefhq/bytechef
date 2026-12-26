/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.deployment.AppDeploymentProvider;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizer;
import com.bytechef.ee.automation.app.deployment.ByteChefAppBindingSets;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.ByteChefAppDeployer;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlan;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlanner;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPreconditions;
import com.bytechef.ee.automation.app.promotion.plan.ByteChefAppPromotionPreconditions;
import com.bytechef.ee.automation.app.promotion.plan.ChangeClass;
import com.bytechef.ee.automation.app.promotion.plan.PlannedChange;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceService.CreatedAppInstance;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.ee.automation.promotion.util.PromotionEnvironmentUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppInstancePromotionApplier {

    public static final String APPLIED_CHANGES = AppInstancePromotionChanges.APPLIED_CHANGES;
    public static final String DIFFERENT_VERSION_DEPLOYED = "a different version was deployed";
    public static final String DROPPED = "Dropped";
    public static final String DROPPED_CHANGES = AppInstancePromotionChanges.DROPPED_CHANGES;
    public static final String INSTANCE_TERMINATED = "instance terminated";
    public static final String PENDING_CHANGES = AppInstancePromotionChanges.PENDING_CHANGES;
    public static final String REVERTED_CHANGES = AppInstancePromotionChanges.REVERTED_CHANGES;
    public static final String SKIPPED_CHANGES = AppInstancePromotionChanges.SKIPPED_CHANGES;
    public static final String SUPERSEDED = "superseded";
    public static final String WARNINGS = AppInstancePromotionChanges.WARNINGS;

    private static final String APP_DEPLOY = "APP_DEPLOY";
    private static final String APP_INSTANCE = "AppInstance";
    private static final String DEPLOYMENT_CANCELED = "The deployment was canceled";
    private static final String DEPLOYMENT_FAILED = "The deployment failed";

    private static final Logger log = LoggerFactory.getLogger(AppInstancePromotionApplier.class);

    private final AppAuditPublisher appAuditPublisher;
    private final AppDeploymentService appDeploymentService;
    private final AppDeploymentSynchronizer appDeploymentSynchronizer;
    private final AppInstancePromotionBindingWriter appInstancePromotionBindingWriter;
    private final AppInstancePromotionPlanner appInstancePromotionPlanner;
    private final AppInstancePromotionPreconditions appInstancePromotionPreconditions;
    private final AppInstancePromotionService appInstancePromotionService;
    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final TransactionTemplate auditTransactionTemplate;
    private final ByteChefAppDeployer byteChefAppDeployer;
    private final PermissionService permissionService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionApplier(
        AppAuditPublisher appAuditPublisher, AppDeploymentService appDeploymentService,
        AppDeploymentSynchronizer appDeploymentSynchronizer,
        AppInstancePromotionBindingWriter appInstancePromotionBindingWriter,
        AppInstancePromotionPlanner appInstancePromotionPlanner,
        AppInstancePromotionPreconditions appInstancePromotionPreconditions,
        AppInstancePromotionService appInstancePromotionService, AppInstanceService appInstanceService,
        AppService appService, ByteChefAppDeployer byteChefAppDeployer, PermissionService permissionService,
        PlatformTransactionManager transactionManager, UserService userService) {

        this.appAuditPublisher = appAuditPublisher;
        this.appDeploymentService = appDeploymentService;
        this.appDeploymentSynchronizer = appDeploymentSynchronizer;
        this.appInstancePromotionBindingWriter = appInstancePromotionBindingWriter;
        this.appInstancePromotionPlanner = appInstancePromotionPlanner;
        this.appInstancePromotionPreconditions = appInstancePromotionPreconditions;
        this.appInstancePromotionService = appInstancePromotionService;
        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.byteChefAppDeployer = byteChefAppDeployer;
        this.permissionService = permissionService;
        this.userService = userService;

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        this.auditTransactionTemplate = transactionTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public StepAResult applyStepA(
        long sourceId, Environment targetEnvironment, Map<Long, Long> connectionMappings,
        @Nullable String expectedHash, Map<String, String> parameters) {

        AppInstance source = lockSource(sourceId);

        AppVersion appVersion = appInstancePromotionPreconditions.resolveAppVersion(source, parameters);

        Optional<AppInstance> existingTargetOptional =
            appInstanceService.fetchAppInstanceByLineage(source.getLineageUuid(), targetEnvironment);

        AppInstance existingTarget = null;

        if (existingTargetOptional.isPresent()) {
            AppInstance lineageTarget = existingTargetOptional.get();

            existingTarget = lockExistingTarget(lineageTarget.getId());
        }

        AppInstancePromotionPlan appInstancePromotionPlan = appInstancePromotionPlanner.plan(
            source, existingTarget, targetEnvironment, appVersion, connectionMappings);

        checkAcknowledged(expectedHash, appInstancePromotionPlan);

        appInstancePromotionPreconditions.checkConnectionEdit(appInstancePromotionPlan, existingTarget);

        DeployMode deployMode = resolveDeployMode(source, existingTarget, appVersion);

        boolean created = existingTarget == null;

        AppInstance target = created ? createTarget(source, targetEnvironment) : existingTarget;

        if (deployMode == DeployMode.BYTECHEF) {
            return applyByteChefPromotion(source, target, created, appVersion, appInstancePromotionPlan);
        }

        List<RecordedChange> appliedWidenings = appInstancePromotionBindingWriter.applyWidenings(
            target, toRecordedChanges(appInstancePromotionPlan.widenings()));

        List<RecordedChange> pendingChanges = withWrittenBindingVersions(
            toRecordedChanges(appInstancePromotionPlan.deferred()), appliedWidenings);

        AppInstancePromotion appInstancePromotion = createPromotion(
            source, target, appVersion, deployMode,
            deployMode == DeployMode.ALREADY_LIVE ? target.getCurrentAppDeploymentId() : null, appliedWidenings,
            pendingChanges, appInstancePromotionPlan.warnings());

        if (created) {
            publishTargetCreatedAuditEvent(appInstancePromotion, target);
        }

        if (deployMode == DeployMode.ALREADY_LIVE) {
            appInstancePromotion = completeStage3(appInstancePromotion, target);
        } else if (appInstancePromotion.getStatus() == AppInstancePromotionStatus.COMPLETED) {
            publishAuditEvent(AppAuditEvent.APP_PROMOTION_COMPLETED, appInstancePromotion, target);
        }

        return new StepAResult(
            target.getId(), created, appInstancePromotion.getId(), appInstancePromotion.getStatus(),
            deployMode == DeployMode.PROVIDER, appVersion.getId(), appInstancePromotionPlan.unresolvedConnectionIds(),
            appInstancePromotionPlan.warnings());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDeployment(long promotionId, AppDeploymentDTO appDeployment) {
        Optional<LockedPromotion> lockedPromotionOptional = lockOpenPromotion(promotionId);

        if (lockedPromotionOptional.isEmpty()) {
            return;
        }

        LockedPromotion lockedPromotion = lockedPromotionOptional.get();

        AppInstancePromotion appInstancePromotion = lockedPromotion.appInstancePromotion();

        appInstancePromotion.setAppDeploymentId(appDeployment.id());

        AppDeploymentStatus status = appDeployment.status();

        if (status == AppDeploymentStatus.FAILED || status == AppDeploymentStatus.CANCELED) {
            fail(
                appInstancePromotion, lockedPromotion.target(),
                getDeploymentEndReason(status, appDeployment.errorMessage()), true);
        } else if (status == AppDeploymentStatus.READY) {
            completeStage3(appInstancePromotion, lockedPromotion.target());
        } else {
            appInstancePromotionService.update(appInstancePromotion);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void dropPromotion(long promotionId) {
        Optional<LockedPromotion> lockedPromotionOptional = lockOpenPromotion(promotionId);

        if (lockedPromotionOptional.isEmpty()) {
            return;
        }

        LockedPromotion lockedPromotion = lockedPromotionOptional.get();

        AppInstancePromotion appInstancePromotion = lockedPromotion.appInstancePromotion();

        if (appInstancePromotion.getStatus() == AppInstancePromotionStatus.DEPLOYING) {
            throw new ConfigurationException(
                "A deployment of app instance %s is in progress; its promotion cannot be dropped".formatted(
                    appInstancePromotion.getTargetAppInstanceId()),
                AppErrorType.APP_PROMOTION_IN_PROGRESS);
        }

        fail(appInstancePromotion, lockedPromotion.target(), DROPPED, true);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void runStage3(long promotionId) {
        completeOpenPromotion(promotionId, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void runStage3(long promotionId, long appDeploymentId) {
        completeOpenPromotion(promotionId, appDeploymentId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void runFailurePath(long promotionId, String reason, boolean revert) {
        failOpenPromotion(promotionId, null, reason, revert);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void runFailurePath(long promotionId, long appDeploymentId, String reason, boolean revert) {
        failOpenPromotion(promotionId, appDeploymentId, reason, revert);
    }

    static String getDeploymentEndReason(AppDeploymentStatus status, @Nullable String errorMessage) {
        if (StringUtils.isNotBlank(errorMessage)) {
            return errorMessage;
        }

        return status == AppDeploymentStatus.CANCELED ? DEPLOYMENT_CANCELED : DEPLOYMENT_FAILED;
    }

    private StepAResult applyByteChefPromotion(
        AppInstance source, AppInstance target, boolean created, AppVersion appVersion,
        AppInstancePromotionPlan appInstancePromotionPlan) {

        List<PlannedChange> plannedChanges = new ArrayList<>(appInstancePromotionPlan.widenings());

        plannedChanges.addAll(appInstancePromotionPlan.deferred());

        List<RecordedChange> appliedChanges = appInstancePromotionBindingWriter.applyByteChefChanges(
            target, toRecordedChanges(plannedChanges),
            ByteChefAppBindingSets.getDataTableBindings(ByteChefAppBindingSets.getBindingSet(appVersion)));

        String targetLabel = created
            ? "the new app instance in " + PromotionEnvironmentUtils.displayName(target.getEnvironment())
            : "app instance " + target.getId();

        byteChefAppDeployer.checkBindingsUnchanged(
            target, appVersion, targetLabel, ByteChefAppPromotionPreconditions.BINDINGS_RECOVERY);

        AppInstancePromotion appInstancePromotion = createPromotion(
            source, target, appVersion, DeployMode.BYTECHEF, deployByteChefVersion(target, appVersion),
            appliedChanges, List.of(), appInstancePromotionPlan.warnings());

        if (created) {
            publishTargetCreatedAuditEvent(appInstancePromotion, target);
        }

        publishAuditEvent(AppAuditEvent.APP_PROMOTION_COMPLETED, appInstancePromotion, target);

        return new StepAResult(
            target.getId(), created, appInstancePromotion.getId(), appInstancePromotion.getStatus(), false,
            appVersion.getId(), appInstancePromotionPlan.unresolvedConnectionIds(),
            appInstancePromotionPlan.warnings());
    }

    private void checkAcknowledged(@Nullable String expectedHash, AppInstancePromotionPlan appInstancePromotionPlan) {
        if (expectedHash == null) {
            boolean hasDestructiveChanges = appInstancePromotionPlan.promotionChanges()
                .stream()
                .anyMatch(PromotionChange::destructive);

            if (hasDestructiveChanges) {
                throw new ConfigurationException(
                    "Review the changes of the promotion and acknowledge them before promoting",
                    AppErrorType.APP_PROMOTION_ACKNOWLEDGEMENT_REQUIRED);
            }

            return;
        }

        PromotionChangeHashes.checkNotStale(expectedHash, appInstancePromotionPlan.destructiveChangesHash());
    }

    private void checkDeployable(
        AppInstance target, AppDeploymentProvider appDeploymentProvider, long deploymentConnectionId,
        AppVersion appVersion) {

        if (!appDeploymentSynchronizer.isConnectionOfProviderComponent(appDeploymentProvider, deploymentConnectionId)) {
            throw new ConfigurationException(
                AppDeploymentSynchronizer.CONNECTION_COMPONENT_MISMATCH_MESSAGE,
                AppErrorType.APP_DEPLOYMENT_PROVIDER_UNAVAILABLE);
        }

        if (!hasGitReferenceFor(target.getHostingTarget(), appVersion)) {
            throw new ConfigurationException(
                "App version %s has no git reference the %s deployment provider can deploy".formatted(
                    appVersion.getName(), target.getHostingTarget()),
                AppErrorType.APP_DEPLOYMENT_PROVIDER_UNAVAILABLE);
        }

        if (!permissionService.hasResourceScope(target.getId(), APP_INSTANCE, APP_DEPLOY)) {
            throw new AccessDeniedException("Access Denied");
        }
    }

    private AppInstancePromotion completeStage3(AppInstancePromotion appInstancePromotion, AppInstance target) {
        Map<String, ?> changes = appInstancePromotion.getChanges();

        List<RecordedChange> appliedChanges = new ArrayList<>(RecordedChange.ofAll(changes.get(APPLIED_CHANGES)));
        List<RecordedChange> applicableChanges = new ArrayList<>();
        List<RecordedChange> skippedChanges = new ArrayList<>(RecordedChange.ofAll(changes.get(SKIPPED_CHANGES)));

        for (RecordedChange pendingChange : RecordedChange.ofAll(changes.get(PENDING_CHANGES))) {
            if (appInstancePromotionBindingWriter.isBindingUnchanged(target.getId(), pendingChange)) {
                applicableChanges.add(pendingChange);
            } else {
                skippedChanges.add(pendingChange);
            }
        }

        appInstancePromotionBindingWriter.applyDeferredChanges(target, applicableChanges);

        appliedChanges.addAll(applicableChanges);

        Map<String, Object> updatedChanges = new HashMap<>(changes);

        updatedChanges.put(APPLIED_CHANGES, RecordedChange.toMaps(appliedChanges));
        updatedChanges.put(PENDING_CHANGES, List.of());
        updatedChanges.put(SKIPPED_CHANGES, RecordedChange.toMaps(skippedChanges));

        appInstancePromotion.setChanges(updatedChanges);
        appInstancePromotion.setStatus(AppInstancePromotionStatus.COMPLETED);

        AppInstancePromotion completedAppInstancePromotion = appInstancePromotionService.update(appInstancePromotion);

        publishAuditEvent(AppAuditEvent.APP_PROMOTION_COMPLETED, completedAppInstancePromotion, target);

        return completedAppInstancePromotion;
    }

    private void completeOpenPromotion(long promotionId, @Nullable Long appDeploymentId) {
        Optional<LockedPromotion> lockedPromotionOptional = lockOpenPromotion(promotionId);

        if (lockedPromotionOptional.isEmpty()) {
            return;
        }

        LockedPromotion lockedPromotion = lockedPromotionOptional.get();

        AppInstancePromotion appInstancePromotion = lockedPromotion.appInstancePromotion();

        recordDeploymentId(appInstancePromotion, appDeploymentId);

        completeStage3(appInstancePromotion, lockedPromotion.target());
    }

    private static int countChanges(Map<String, ?> changes, String changeListName) {
        return changes.get(changeListName) instanceof List<?> changeList ? changeList.size() : 0;
    }

    private AppInstancePromotion createPromotion(
        AppInstance source, AppInstance target, AppVersion appVersion, DeployMode deployMode,
        @Nullable Long appDeploymentId, List<RecordedChange> appliedChanges, List<RecordedChange> pendingChanges,
        List<String> warnings) {

        AppInstancePromotion appInstancePromotion = new AppInstancePromotion();

        appInstancePromotion.setAppDeploymentId(appDeploymentId);
        appInstancePromotion.setAppVersionId(appVersion.getId());
        appInstancePromotion.setSourceAppInstanceId(source.getId());
        appInstancePromotion.setTargetAppInstanceId(target.getId());

        Map<String, Object> changes = new LinkedHashMap<>();

        changes.put(APPLIED_CHANGES, RecordedChange.toMaps(appliedChanges));
        changes.put(DROPPED_CHANGES, List.of());
        changes.put(PENDING_CHANGES, RecordedChange.toMaps(pendingChanges));
        changes.put(REVERTED_CHANGES, List.of());
        changes.put(SKIPPED_CHANGES, List.of());
        changes.put(WARNINGS, warnings);

        appInstancePromotion.setChanges(changes);

        if (deployMode == DeployMode.PROVIDER) {
            appInstancePromotion.setStatus(AppInstancePromotionStatus.DEPLOYING);
        } else if (pendingChanges.isEmpty()) {
            appInstancePromotion.setStatus(AppInstancePromotionStatus.COMPLETED);
        } else {
            appInstancePromotion.setStatus(AppInstancePromotionStatus.BINDINGS_ONLY);
        }

        return appInstancePromotionService.create(appInstancePromotion);
    }

    private AppInstance createTarget(AppInstance source, Environment targetEnvironment) {
        User currentUser = userService.getCurrentUser();

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(source.getAppId());
        appInstance.setEnvironment(targetEnvironment);
        appInstance.setHostingTarget(source.getHostingTarget());
        appInstance.setLineageUuid(source.getLineageUuid());
        appInstance.setName(source.getName());
        appInstance.setOwnerUserId(currentUser.getId());
        appInstance.setUserAuthMode(
            source.getHostingTarget() == AppHostingTarget.BYTECHEF ? AppUserAuthMode.REQUIRED : AppUserAuthMode.NONE);
        appInstance.setVisibility(source.getVisibility());
        appInstance.setWorkspaceId(source.getWorkspaceId());

        CreatedAppInstance createdAppInstance;

        try {
            createdAppInstance = appInstanceService.create(appInstance);
        } catch (ConfigurationException configurationException) {
            if (isNameConflict(configurationException)) {
                throw new ConfigurationException(
                    "An app instance named '%s' already exists in %s".formatted(source.getName(), targetEnvironment),
                    EnvironmentPromotionErrorType.TARGET_NAME_CONFLICT);
            }

            throw configurationException;
        }

        AppInstance createdTarget = createdAppInstance.appInstance();

        appInstanceService.lockAppInstance(createdTarget.getId());

        return appInstanceService.updateStatus(createdTarget.getId(), AppInstanceStatus.SUSPENDED);
    }

    private long deployByteChefVersion(AppInstance target, AppVersion appVersion) {
        if (isCurrentVersion(target, appVersion)) {
            return Objects.requireNonNull(target.getCurrentAppDeploymentId());
        }

        AppDeploymentDTO appDeployment = byteChefAppDeployer.deploy(target, appVersion);

        return appDeployment.id();
    }

    private void fail(
        AppInstancePromotion appInstancePromotion, AppInstance target, String reason, boolean revert) {

        Map<String, ?> changes = appInstancePromotion.getChanges();

        List<RecordedChange> appliedChanges = new ArrayList<>(RecordedChange.ofAll(changes.get(APPLIED_CHANGES)));
        List<RecordedChange> droppedChanges = new ArrayList<>(RecordedChange.ofAll(changes.get(DROPPED_CHANGES)));
        List<RecordedChange> revertedChanges = new ArrayList<>(RecordedChange.ofAll(changes.get(REVERTED_CHANGES)));
        List<RecordedChange> skippedChanges = new ArrayList<>(RecordedChange.ofAll(changes.get(SKIPPED_CHANGES)));

        if (revert) {
            List<RecordedChange> appliedWidenings = appliedChanges.stream()
                .filter(appliedChange -> appliedChange.changeClass() == ChangeClass.WIDENING)
                .toList();

            List<RecordedChange> revertibleWidenings = new ArrayList<>();

            for (RecordedChange appliedWidening : appliedWidenings) {
                if (appInstancePromotionBindingWriter.isBindingUnchanged(target.getId(), appliedWidening)) {
                    revertibleWidenings.add(appliedWidening);
                } else {
                    skippedChanges.add(appliedWidening);
                }
            }

            appInstancePromotionBindingWriter.revertWidenings(target, revertibleWidenings);

            appliedChanges.removeAll(revertibleWidenings);
            revertedChanges.addAll(revertibleWidenings);
        }

        droppedChanges.addAll(RecordedChange.ofAll(changes.get(PENDING_CHANGES)));

        Map<String, Object> updatedChanges = new HashMap<>(changes);

        updatedChanges.put(APPLIED_CHANGES, RecordedChange.toMaps(appliedChanges));
        updatedChanges.put(DROPPED_CHANGES, RecordedChange.toMaps(droppedChanges));
        updatedChanges.put(PENDING_CHANGES, List.of());
        updatedChanges.put(REVERTED_CHANGES, RecordedChange.toMaps(revertedChanges));
        updatedChanges.put(SKIPPED_CHANGES, RecordedChange.toMaps(skippedChanges));

        appInstancePromotion.setChanges(updatedChanges);
        appInstancePromotion.setReason(reason);
        appInstancePromotion.setStatus(AppInstancePromotionStatus.FAILED);

        AppInstancePromotion failedAppInstancePromotion = appInstancePromotionService.update(appInstancePromotion);

        publishAuditEvent(AppAuditEvent.APP_PROMOTION_FAILED, failedAppInstancePromotion, target);
    }

    private void failOpenPromotion(
        long promotionId, @Nullable Long appDeploymentId, String reason, boolean revert) {

        Optional<LockedPromotion> lockedPromotionOptional = lockOpenPromotion(promotionId);

        if (lockedPromotionOptional.isEmpty()) {
            return;
        }

        LockedPromotion lockedPromotion = lockedPromotionOptional.get();

        AppInstancePromotion appInstancePromotion = lockedPromotion.appInstancePromotion();

        recordDeploymentId(appInstancePromotion, appDeploymentId);

        fail(appInstancePromotion, lockedPromotion.target(), reason, revert);
    }

    private static boolean hasGitReferenceFor(AppHostingTarget hostingTarget, AppVersion appVersion) {
        boolean hasGitRef = StringUtils.isNotBlank(appVersion.getGitRef());

        return switch (hostingTarget) {
            case VERCEL -> hasGitRef;
            case SELF_HOSTED -> hasGitRef || StringUtils.isNotBlank(appVersion.getGitCommitSha());
            case BYTECHEF -> false;
        };
    }

    private boolean isCurrentVersion(AppInstance target, AppVersion appVersion) {
        Long currentAppDeploymentId = target.getCurrentAppDeploymentId();

        if (currentAppDeploymentId == null) {
            return false;
        }

        AppDeployment currentAppDeployment = appDeploymentService.getAppDeployment(currentAppDeploymentId);

        return Objects.equals(currentAppDeployment.getAppVersionId(), appVersion.getId());
    }

    private static boolean isNameConflict(ConfigurationException configurationException) {
        AppErrorType nameAlreadyExists = AppErrorType.APP_INSTANCE_NAME_ALREADY_EXISTS;

        return configurationException.getEntityClass() == nameAlreadyExists.getErrorClass() &&
            configurationException.getErrorKey() == nameAlreadyExists.getErrorKey();
    }

    private AppInstance lockExistingTarget(long targetId) {
        appInstanceService.lockAppInstance(targetId);

        AppInstance target = appInstanceService.getAppInstance(targetId);

        if (target.getStatus() == AppInstanceStatus.TERMINATED) {
            throw new ConfigurationException(
                "App instance %s is terminated".formatted(targetId), AppErrorType.APP_INSTANCE_TERMINATED);
        }

        Optional<AppInstancePromotion> openPromotionOptional =
            appInstancePromotionService.fetchOpenPromotion(targetId);

        if (openPromotionOptional.isPresent()) {
            AppInstancePromotion openPromotion = openPromotionOptional.get();

            if (openPromotion.getStatus() == AppInstancePromotionStatus.DEPLOYING) {
                throw new ConfigurationException(
                    "A promotion of app instance %s is in progress".formatted(targetId),
                    AppErrorType.APP_PROMOTION_IN_PROGRESS);
            }

            AppInstancePromotion lockedOpenPromotion = appInstancePromotionService.lockPromotion(openPromotion.getId());

            fail(lockedOpenPromotion, target, SUPERSEDED, false);
        }

        return target;
    }

    private Optional<LockedPromotion> lockOpenPromotion(long promotionId) {
        AppInstancePromotion appInstancePromotion = appInstancePromotionService.getPromotion(promotionId);

        long targetId = appInstancePromotion.getTargetAppInstanceId();

        appInstanceService.lockAppInstance(targetId);

        AppInstancePromotion lockedAppInstancePromotion = appInstancePromotionService.lockPromotion(promotionId);

        AppInstancePromotionStatus status = lockedAppInstancePromotion.getStatus();

        if (!status.isOpen()) {
            return Optional.empty();
        }

        return Optional.of(
            new LockedPromotion(lockedAppInstancePromotion, appInstanceService.getAppInstance(targetId)));
    }

    private AppInstance lockSource(long sourceId) {
        AppInstance source = appInstanceService.getAppInstance(sourceId);

        appService.lockAppReference(source.getAppId());
        appInstanceService.lockLineage(source.getLineageUuid());

        AppInstance lockedSource = appInstanceService.getAppInstance(sourceId);

        if (!Objects.equals(lockedSource.getLineageUuid(), source.getLineageUuid())) {
            throw new ConfigurationException(
                "The promotion targets of app instance %s changed; review the promotion again".formatted(sourceId),
                EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE);
        }

        return lockedSource;
    }

    private void publishAuditEvent(
        AppAuditEvent appAuditEvent, AppInstancePromotion appInstancePromotion, AppInstance target) {

        Map<String, ?> changes = appInstancePromotion.getChanges();

        Map<String, Object> auditData = new HashMap<>();

        auditData.put("appInstancePromotionId", appInstancePromotion.getId());
        auditData.put("appInstanceId", target.getId());
        auditData.put("appliedCount", countChanges(changes, APPLIED_CHANGES));
        auditData.put("skippedCount", countChanges(changes, SKIPPED_CHANGES));
        auditData.put("revertedCount", countChanges(changes, REVERTED_CHANGES));

        Long appDeploymentId = appInstancePromotion.getAppDeploymentId();

        if (appDeploymentId != null) {
            auditData.put("appDeploymentId", appDeploymentId);
        }

        publishAfterCommit(appAuditEvent, target.getAppId(), auditData, appInstancePromotion.getId());
    }

    private void publishAfterCommit(
        AppAuditEvent appAuditEvent, long appId, Map<String, Object> auditData, long promotionId) {

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            publishInOwnTransaction(appAuditEvent, appId, auditData, promotionId);

            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                publishInOwnTransaction(appAuditEvent, appId, auditData, promotionId);
            }
        });
    }

    private void publishInOwnTransaction(
        AppAuditEvent appAuditEvent, long appId, Map<String, Object> auditData, long promotionId) {

        try {
            auditTransactionTemplate.executeWithoutResult(
                transactionStatus -> appAuditPublisher.publish(appAuditEvent, appId, auditData));
        } catch (RuntimeException exception) {
            log.warn(
                "The {} audit event of app instance promotion {} could not be recorded", appAuditEvent, promotionId,
                exception);
        }
    }

    private void publishTargetCreatedAuditEvent(AppInstancePromotion appInstancePromotion, AppInstance target) {
        Environment environment = target.getEnvironment();

        Map<String, Object> auditData = Map.of(
            "appInstanceId", target.getId(), "name", target.getName(), "workspaceId", target.getWorkspaceId(),
            "environment", environment.name());

        publishAfterCommit(
            AppAuditEvent.APP_INSTANCE_CREATED, target.getAppId(), auditData, appInstancePromotion.getId());
    }

    private static void recordDeploymentId(
        AppInstancePromotion appInstancePromotion, @Nullable Long appDeploymentId) {

        if (appDeploymentId != null && appInstancePromotion.getAppDeploymentId() == null) {
            appInstancePromotion.setAppDeploymentId(appDeploymentId);
        }
    }

    private DeployMode resolveDeployMode(AppInstance source, @Nullable AppInstance target, AppVersion appVersion) {
        if (source.getHostingTarget() == AppHostingTarget.BYTECHEF) {
            return DeployMode.BYTECHEF;
        }

        if (target == null) {
            return DeployMode.NO_PROVIDER;
        }

        appDeploymentService.checkNoDeploymentInProgress(target.getId());

        if (isCurrentVersion(target, appVersion)) {
            return DeployMode.ALREADY_LIVE;
        }

        Long deploymentConnectionId = target.getDeploymentConnectionId();

        if (deploymentConnectionId == null) {
            return DeployMode.NO_PROVIDER;
        }

        Optional<AppDeploymentProvider> appDeploymentProviderOptional =
            appDeploymentSynchronizer.fetchProvider(target.getHostingTarget());

        if (appDeploymentProviderOptional.isEmpty()) {
            return DeployMode.NO_PROVIDER;
        }

        checkDeployable(target, appDeploymentProviderOptional.get(), deploymentConnectionId, appVersion);

        return DeployMode.PROVIDER;
    }

    private static List<RecordedChange> toRecordedChanges(List<PlannedChange> plannedChanges) {
        return plannedChanges.stream()
            .map(RecordedChange::of)
            .toList();
    }

    private static List<RecordedChange> withWrittenBindingVersions(
        List<RecordedChange> deferredChanges, List<RecordedChange> appliedWidenings) {

        Map<String, Long> writtenBindingVersions = new HashMap<>();

        for (RecordedChange appliedWidening : appliedWidenings) {
            Long bindingId = appliedWidening.bindingId();
            Long bindingVersion = appliedWidening.bindingVersion();

            if (bindingId != null && bindingVersion != null) {
                writtenBindingVersions.put(bindingReference(appliedWidening, bindingId), bindingVersion);
            }
        }

        List<RecordedChange> versionedDeferredChanges = new ArrayList<>();

        for (RecordedChange deferredChange : deferredChanges) {
            Long bindingId = deferredChange.bindingId();

            Long writtenBindingVersion = bindingId == null
                ? null : writtenBindingVersions.get(bindingReference(deferredChange, bindingId));

            versionedDeferredChanges.add(
                writtenBindingVersion == null ? deferredChange
                    : deferredChange.withBindingVersion(writtenBindingVersion));
        }

        return versionedDeferredChanges;
    }

    private static String bindingReference(RecordedChange recordedChange, long bindingId) {
        String assetType = recordedChange.assetType();

        String bindingTable = assetType.startsWith(AppInstancePromotionPlanner.APP_CONNECTION)
            ? AppInstancePromotionPlanner.APP_CONNECTION : assetType;

        return bindingTable + "|" + bindingId;
    }

    private enum DeployMode {

        ALREADY_LIVE, BYTECHEF, NO_PROVIDER, PROVIDER
    }

    private record LockedPromotion(AppInstancePromotion appInstancePromotion, AppInstance target) {
    }

    @SuppressFBWarnings("EI")
    public record StepAResult(
        long targetAppInstanceId, boolean created, long promotionId, AppInstancePromotionStatus status,
        boolean deployNeeded, long appVersionId, List<Long> unresolvedConnectionIds, List<String> warnings) {

        public StepAResult {
            unresolvedConnectionIds = List.copyOf(unresolvedConnectionIds);
            warnings = List.copyOf(warnings);
        }
    }
}
