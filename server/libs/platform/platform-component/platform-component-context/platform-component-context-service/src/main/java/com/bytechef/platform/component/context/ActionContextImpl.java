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

package com.bytechef.platform.component.context;

import com.bytechef.atlas.coordinator.event.TaskProgressedApplicationEvent;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Approval.Links;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.log.LogFileStorageWriter;
import com.bytechef.platform.component.task.TaskKey;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.execution.ApprovalId;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.token.ApprovalFormUrls;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
class ActionContextImpl extends ContextImpl implements ActionContext, ActionContextAware {

    private final String actionName;
    private @Nullable Approval approval;
    private final @Nullable ApprovalTokens approvalTokens;
    private final CacheManager cacheManager;
    private final @Nullable ComponentConnection componentConnection;
    private final String componentName;
    private final int componentVersion;
    private final Data data;
    private final DataStorage dataStorage;
    private final boolean editorEnvironment;
    private final Event event;
    private final ApplicationEventPublisher eventPublisher;
    private final HttpClientExecutor httpClientExecutor;
    private final @Nullable Long jobPrincipalId;
    private final @Nullable Long jobPrincipalWorkflowId;
    private final @Nullable Long jobId;
    private final @Nullable LogFileStorageWriter logFileStorageWriter;
    private final @Nullable ActionContextImpl parentContext;
    private final boolean pausableTestRun;
    private final boolean runControlDisabled;
    private volatile @Nullable String jobResumeId;
    private volatile @Nullable Suspend suspend;
    private volatile boolean suspendDeferred;
    private final @Nullable BooleanSupplier suspendReservation;
    private final @Nullable ActionContextAware suspendTarget;
    private final @Nullable PlatformType type;
    private final @Nullable String publicUrl;
    private final long taskExecutionId;
    private final @Nullable TaskKey taskKey;
    private final TempFileStorage tempFileStorage;
    private final String tenantId;
    private final boolean testRunPauseDisabled;
    private final @Nullable Tracer tracer;
    private final @Nullable String workflowId;
    private final @Nullable Long environmentId;

    @SuppressFBWarnings("EI")
    private ActionContextImpl(Builder builder) {
        super(
            builder.componentName, builder.componentVersion, builder.actionName, builder.componentConnection,
            builder.jobId, builder.taskExecutionId, builder.editorEnvironment, builder.httpClientExecutor,
            builder.tempFileStorage, builder.logFileStorageWriter, true, null);

        this.actionName = builder.actionName;
        this.approvalTokens = builder.approvalTokens;
        this.cacheManager = builder.cacheManager;
        this.componentConnection = builder.componentConnection;
        this.componentName = builder.componentName;
        this.componentVersion = builder.componentVersion;
        this.dataStorage = builder.dataStorage;
        this.editorEnvironment = builder.editorEnvironment;
        this.eventPublisher = builder.eventPublisher;
        this.httpClientExecutor = builder.httpClientExecutor;
        this.logFileStorageWriter = builder.logFileStorageWriter;
        this.parentContext = builder.parentContext;
        this.pausableTestRun = builder.pausableTestRun;
        this.runControlDisabled = builder.runControlDisabled;
        this.taskExecutionId = builder.taskExecutionId;
        this.taskKey = builder.taskKey;
        this.tempFileStorage = builder.tempFileStorage;
        this.tenantId = TenantContext.getCurrentTenantId();
        this.testRunPauseDisabled = builder.testRunPauseDisabled;
        this.tracer = builder.tracer;

        if (builder.jobId != null && builder.publicUrl != null && !builder.runControlDisabled) {
            this.approval = new ApprovalImpl(
                tenantId, builder.jobId, builder.taskExecutionId, builder.publicUrl, builder.approvalTokens);
        }

        this.data = new DataImpl(
            builder.dataStorage, builder.componentName, builder.componentVersion, builder.actionName,
            builder.jobPrincipalId, builder.jobPrincipalWorkflowId, builder.jobId, builder.workflowId,
            builder.cacheManager, builder.environmentId, builder.type, builder.editorEnvironment);
        this.environmentId = builder.environmentId;
        this.event = builder.jobId == null || builder.runControlDisabled
            ? progress -> {}
            : new EventImpl(builder.eventPublisher, builder.jobId);
        this.jobPrincipalId = builder.jobPrincipalId;
        this.jobPrincipalWorkflowId = builder.jobPrincipalWorkflowId;
        this.jobId = builder.jobId;
        this.publicUrl = builder.publicUrl;
        this.suspendReservation = builder.suspendReservation;
        this.suspendTarget = builder.suspendTarget;
        this.type = builder.type;
        this.workflowId = builder.workflowId;
    }

    static Builder builder(
        String componentName, int componentVersion, String actionName, boolean editorEnvironment,
        CacheManager cacheManager, DataStorage dataStorage, ApplicationEventPublisher eventPublisher,
        HttpClientExecutor httpClientExecutor, TempFileStorage tempFileStorage,
        @Nullable ApprovalTokens approvalTokens) {

        return new Builder(
            componentName, componentVersion, actionName, editorEnvironment, cacheManager, dataStorage, eventPublisher,
            httpClientExecutor, tempFileStorage, approvalTokens);
    }

    @Override
    public ActionContext toActionContext(
        String componentName, int componentVersion, String actionName,
        @Nullable ComponentConnection componentConnection) {

        return builder(
            componentName, componentVersion, actionName, editorEnvironment, cacheManager, dataStorage,
            eventPublisher, httpClientExecutor, tempFileStorage, approvalTokens)
                .componentConnection(componentConnection)
                .environmentId(environmentId)
                .jobId(jobId)
                .jobPrincipalId(jobPrincipalId)
                .jobPrincipalWorkflowId(jobPrincipalWorkflowId)
                .logFileStorageWriter(logFileStorageWriter)
                .publicUrl(publicUrl)
                .runControlDisabled(runControlDisabled)
                .taskExecutionId(taskExecutionId)
                .taskKey(taskKey)
                .type(type)
                .workflowId(workflowId)
                .build();
    }

    @Override
    public ActionContextAware createMemberContext(BooleanSupplier suspendReservation) {
        return builder(
            componentName, componentVersion, actionName, editorEnvironment, cacheManager, dataStorage,
            eventPublisher, httpClientExecutor, tempFileStorage, approvalTokens)
                .componentConnection(componentConnection)
                .environmentId(environmentId)
                .jobId(jobId)
                .jobPrincipalId(jobPrincipalId)
                .jobPrincipalWorkflowId(jobPrincipalWorkflowId)
                .logFileStorageWriter(logFileStorageWriter)
                .parentContext(this, suspendReservation)
                .pausableTestRun(isPausableTestRun())
                .publicUrl(publicUrl)
                .taskExecutionId(taskExecutionId)
                .taskKey(taskKey)
                .tracer(tracer)
                .type(type)
                .workflowId(workflowId)
                .build();
    }

    // The entries of a member go to the buffer of the task, which is the one that is flushed
    @Override
    public void log(ContextConsumer<Log> logConsumer) {
        if (parentContext == null) {
            super.log(logConsumer);
        } else {
            parentContext.log(logConsumer);
        }
    }

    private String toResumeToken(String innerToken) {
        if (approvalTokens == null) {
            return innerToken;
        }

        return approvalTokens.toSignedTokenIfConfigured(innerToken)
            .orElse(innerToken);
    }

    private String toResumeToken(String innerToken, Instant expiresAt) {
        if (approvalTokens == null) {
            return innerToken;
        }

        Duration remaining = Duration.between(Instant.now(), expiresAt);

        if (remaining.isNegative()) {
            remaining = Duration.ZERO;
        }

        return approvalTokens
            .toSignedTokenIfConfigured(innerToken, remaining.plus(ApprovalFormUrls.APPROVAL_TOKEN_TTL_MARGIN))
            .orElse(innerToken);
    }

    static final class Builder {

        private final String actionName;
        private final @Nullable ApprovalTokens approvalTokens;
        private final CacheManager cacheManager;
        private @Nullable ComponentConnection componentConnection;
        private final String componentName;
        private final int componentVersion;
        private final DataStorage dataStorage;
        private final boolean editorEnvironment;
        private @Nullable Long environmentId;
        private final ApplicationEventPublisher eventPublisher;
        private final HttpClientExecutor httpClientExecutor;
        private @Nullable Long jobId;
        private @Nullable Long jobPrincipalId;
        private @Nullable Long jobPrincipalWorkflowId;
        private @Nullable LogFileStorageWriter logFileStorageWriter;
        private @Nullable ActionContextImpl parentContext;
        private boolean pausableTestRun;
        private @Nullable String publicUrl;
        private @Nullable BooleanSupplier suspendReservation;
        private @Nullable ActionContextAware suspendTarget;
        private long taskExecutionId;
        private boolean testRunPauseDisabled;
        private @Nullable TaskKey taskKey;
        private @Nullable Tracer tracer;
        private final TempFileStorage tempFileStorage;
        private @Nullable PlatformType type;
        private @Nullable String workflowId;

        private Builder(
            String componentName, int componentVersion, String actionName, boolean editorEnvironment,
            CacheManager cacheManager, DataStorage dataStorage, ApplicationEventPublisher eventPublisher,
            HttpClientExecutor httpClientExecutor, TempFileStorage tempFileStorage,
            @Nullable ApprovalTokens approvalTokens) {

            this.componentName = componentName;
            this.componentVersion = componentVersion;
            this.actionName = actionName;
            this.editorEnvironment = editorEnvironment;
            this.cacheManager = cacheManager;
            this.dataStorage = dataStorage;
            this.eventPublisher = eventPublisher;
            this.httpClientExecutor = httpClientExecutor;
            this.tempFileStorage = tempFileStorage;
            this.approvalTokens = approvalTokens;
        }

        Builder componentConnection(@Nullable ComponentConnection componentConnection) {
            this.componentConnection = componentConnection;

            return this;
        }

        Builder tracer(@Nullable Tracer tracer) {
            this.tracer = tracer;

            return this;
        }

        Builder environmentId(@Nullable Long environmentId) {
            this.environmentId = environmentId;

            return this;
        }

        Builder jobId(@Nullable Long jobId) {
            this.jobId = jobId;

            return this;
        }

        Builder jobPrincipalId(@Nullable Long jobPrincipalId) {
            this.jobPrincipalId = jobPrincipalId;

            return this;
        }

        Builder jobPrincipalWorkflowId(@Nullable Long jobPrincipalWorkflowId) {
            this.jobPrincipalWorkflowId = jobPrincipalWorkflowId;

            return this;
        }

        Builder logFileStorageWriter(@Nullable LogFileStorageWriter logFileStorageWriter) {
            this.logFileStorageWriter = logFileStorageWriter;

            return this;
        }

        Builder parentContext(ActionContextImpl parentContext, BooleanSupplier suspendReservation) {
            this.parentContext = parentContext;
            this.suspendReservation = suspendReservation;

            return this;
        }

        Builder pausableTestRun(boolean pausableTestRun) {
            this.pausableTestRun = pausableTestRun;

            return this;
        }

        Builder publicUrl(@Nullable String publicUrl) {
            this.publicUrl = publicUrl;

            return this;
        }

        Builder runControlDisabled(boolean runControlDisabled) {
            this.runControlDisabled = runControlDisabled;

            return this;
        }

        Builder suspendTarget(@Nullable ActionContextAware suspendTarget) {
            this.suspendTarget = suspendTarget;

            return this;
        }

        Builder taskExecutionId(long taskExecutionId) {
            this.taskExecutionId = taskExecutionId;

            return this;
        }

        Builder testRunPauseDisabled(boolean testRunPauseDisabled) {
            this.testRunPauseDisabled = testRunPauseDisabled;

            return this;
        }

        Builder taskKey(@Nullable TaskKey taskKey) {
            this.taskKey = taskKey;

            return this;
        }

        Builder type(@Nullable PlatformType type) {
            this.type = type;

            return this;
        }

        Builder workflowId(@Nullable String workflowId) {
            this.workflowId = workflowId;

            return this;
        }

        ActionContextImpl build() {
            return new ActionContextImpl(this);
        }
    }

    @Override
    public String getTraceId() {
        if (tracer == null) {
            return UUID.randomUUID()
                .toString();
        }

        TraceContext context = tracer.currentTraceContext()
            .context();

        if (context == null) {
            return UUID.randomUUID()
                .toString();
        }

        return context.traceId();
    }

    @Override
    public Links approval(ContextFunction<Approval, Links> approvalFunction) {
        checkRunControl();

        try {
            return approvalFunction.apply(approval);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public <R> R data(ContextFunction<Data, R> dataFunction) {
        try {
            return dataFunction.apply(data);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public void event(Consumer<Event> eventConsumer) {
        eventConsumer.accept(event);
    }

    @Override
    public String getActionName() {
        return actionName;
    }

    @Override
    @Nullable
    public String getResumeUrl() {
        if (runControlDisabled) {
            return null;
        }

        if (suspendTarget != null) {
            return suspendTarget.getResumeUrl();
        }

        if (publicUrl == null || jobId == null) {
            return null;
        }

        return ApprovalFormUrls.toResumeUrl(publicUrl, toResumeToken(getOrCreateJobResumeId(jobId)));
    }

    @Override
    @Nullable
    public ApprovalLinks getApprovalLinks(Instant expiresAt) {
        if (runControlDisabled) {
            return null;
        }

        if (suspendTarget != null) {
            return suspendTarget.getApprovalLinks(expiresAt);
        }

        if (publicUrl == null || jobId == null) {
            return null;
        }

        String resumeId = toResumeToken(getOrCreateJobResumeId(jobId), expiresAt);

        return new ApprovalLinks(
            publicUrl, resumeId, ApprovalFormUrls.toResumeUrl(publicUrl, resumeId),
            ApprovalFormUrls.toFormUrl(publicUrl, resumeId), toShortResumeId(resumeId));
    }

    private @Nullable String toShortResumeId(String resumeId) {
        if (approvalTokens == null) {
            return null;
        }

        return approvalTokens.toShortToken(resumeId)
            .orElse(null);
    }

    private synchronized String getOrCreateJobResumeId(long jobId) {
        String currentJobResumeId = this.jobResumeId;

        if (currentJobResumeId == null) {
            JobResumeId jobResumeId = JobResumeId.of(tenantId, jobId);

            currentJobResumeId = jobResumeId.toString();

            this.jobResumeId = currentJobResumeId;
        }

        return currentJobResumeId;
    }

    @Override
    @Nullable
    public String getJobResumeId() {
        if (suspendTarget != null) {
            return suspendTarget.getJobResumeId();
        }

        return jobResumeId;
    }

    @Override
    @Nullable
    public Suspend getSuspend() {
        if (suspendTarget != null) {
            return suspendTarget.getSuspend();
        }

        Suspend currentSuspend = suspend;
        String currentJobResumeId = jobResumeId;

        if (currentSuspend == null || currentJobResumeId == null) {
            return currentSuspend;
        }

        Map<String, Object> continueParameters = new HashMap<>(currentSuspend.continueParameters());

        continueParameters.put(MetadataConstants.JOB_RESUME_ID, currentJobResumeId);

        return new Suspend(continueParameters, currentSuspend.expiresAt());
    }

    @Override
    public boolean mustDeferSuspend() {
        if (suspendTarget != null) {
            return suspendTarget.mustDeferSuspend();
        }

        if (suspendReservation == null || suspendReservation.getAsBoolean()) {
            return false;
        }

        suspendDeferred = true;

        return true;
    }

    @Override
    public int getToolDepth() {
        if (suspendTarget != null) {
            return suspendTarget.getToolDepth() + 1;
        }

        return parentContext == null ? 0 : parentContext.getToolDepth();
    }

    @Override
    public boolean isSuspendDeferred() {
        return suspendTarget == null ? suspendDeferred : suspendTarget.isSuspendDeferred();
    }

    @Override
    public void suspend(Suspend suspend) {
        checkRunControl();

        if (suspendTarget != null) {
            suspendTarget.suspend(suspend);

            return;
        }

        this.suspend = suspend;
    }

    @Override
    @Nullable
    public Long getJobPrincipalId() {
        return jobPrincipalId;
    }

    @Override
    @Nullable
    public Long getJobPrincipalWorkflowId() {
        return jobPrincipalWorkflowId;
    }

    @Override
    @Nullable
    public Long getJobId() {
        return jobId;
    }

    @Override
    @Nullable
    public Long getTaskExecutionId() {
        return taskExecutionId == 0 ? null : taskExecutionId;
    }

    @Override
    public @Nullable String getTaskKey() {
        return taskKey == null ? null : taskKey.value();
    }

    @Override
    public List<Long> getEarlierJobIds() {
        return taskKey == null ? List.of() : taskKey.earlierJobIds();
    }

    @Override
    public <T> Optional<T> fetchEarlierJobData(long earlierJobId, String key) {
        List<Long> earlierJobIds = getEarlierJobIds();

        if (editorEnvironment || !earlierJobIds.contains(earlierJobId)) {
            return Optional.empty();
        }

        return dataStorage.fetch(
            componentName, DataStorageScope.CURRENT_EXECUTION, String.valueOf(earlierJobId), key,
            Objects.requireNonNull(environmentId), Objects.requireNonNull(type));
    }

    @Override
    @Nullable
    public PlatformType getPlatformType() {
        return type;
    }

    @Override
    @Nullable
    public String getPublicUrl() {
        return publicUrl;
    }

    @Override
    @Nullable
    public String getWorkflowId() {
        return workflowId;
    }

    @Override
    @Nullable
    public Long getEnvironmentId() {
        return environmentId;
    }

    @Override
    public boolean isEditorEnvironment() {
        return editorEnvironment;
    }

    @Override
    public boolean isPausableTestRun() {
        if (testRunPauseDisabled) {
            return false;
        }

        if (suspendTarget != null) {
            return suspendTarget.isPausableTestRun();
        }

        return pausableTestRun;
    }

    @Override
    public ActionContextAware withoutTestRunPause() {
        if (!isPausableTestRun()) {
            return this;
        }

        return copy()
            .suspendTarget(suspendTarget == null ? this : suspendTarget)
            .testRunPauseDisabled(true)
            .build();
    }

    @Override
    public ActionContextAware withoutRunControl() {
        if (runControlDisabled) {
            return this;
        }

        return copy()
            .runControlDisabled(true)
            .build();
    }

    private Builder copy() {
        return builder(
            componentName, componentVersion, actionName, editorEnvironment, cacheManager, dataStorage, eventPublisher,
            httpClientExecutor, tempFileStorage, approvalTokens)
                .componentConnection(componentConnection)
                .environmentId(environmentId)
                .jobId(jobId)
                .jobPrincipalId(jobPrincipalId)
                .jobPrincipalWorkflowId(jobPrincipalWorkflowId)
                .logFileStorageWriter(logFileStorageWriter)
                .publicUrl(publicUrl)
                .runControlDisabled(runControlDisabled)
                .taskExecutionId(taskExecutionId)
                .taskKey(taskKey)
                .testRunPauseDisabled(true)
                .tracer(tracer)
                .type(type)
                .workflowId(workflowId);
    }

    @Override
    public void checkRunControl() {
        if (runControlDisabled) {
            throw new IllegalStateException(
                "An action that a script or a nested agent calls cannot pause the run, so it cannot wait for an " +
                    "approval, an answer or a point in time. Use a workflow step for it instead.");
        }
    }

    @Override
    public ClusterElementContext toClusterElementContext(
        String componentName, int componentVersion, String clusterElementName,
        @Nullable ComponentConnection componentConnection) {

        return ClusterElementContextImpl
            .builder(
                componentName, componentVersion, clusterElementName, editorEnvironment, cacheManager, dataStorage,
                eventPublisher, httpClientExecutor, tempFileStorage)
            .approvalTokens(approvalTokens)
            .componentConnection(componentConnection)
            .environmentId(environmentId)
            .jobId(jobId)
            .jobPrincipalId(jobPrincipalId)
            .jobPrincipalWorkflowId(jobPrincipalWorkflowId)
            .logFileStorageWriter(logFileStorageWriter)
            .publicUrl(publicUrl)
            .runControlDisabled(runControlDisabled)
            .suspendTarget(suspendTarget == null || testRunPauseDisabled ? this : suspendTarget)
            .taskExecutionId(taskExecutionId)
            .taskKey(taskKey)
            .type(type)
            .workflowId(workflowId)
            .build();
    }

    private record ApprovalImpl(
        String tenantId, long jobId, long taskExecutionId, String publicUrl,
        @Nullable ApprovalTokens approvalTokens) implements Approval {

        @Override
        public Links generateLinks() {
            String url = "%s/approvals/%s";
            UUID uuid = UUID.randomUUID();

            String pairUuid = uuid.toString();

            return new Links(
                url.formatted(
                    publicUrl, toApprovalToken(ApprovalId.of(tenantId, jobId, pairUuid, true, taskExecutionId))),
                url.formatted(
                    publicUrl, toApprovalToken(ApprovalId.of(tenantId, jobId, pairUuid, false, taskExecutionId))));
        }

        private String toApprovalToken(ApprovalId approvalId) {
            String innerToken = approvalId.toString();

            if (approvalTokens == null) {
                return innerToken;
            }

            return approvalTokens.toSignedTokenIfConfigured(innerToken)
                .orElse(innerToken);
        }
    }

    private static final class DataImpl implements Data {

        private final String actionName;
        private final String componentName;
        private final Integer componentVersion;
        private final DataStorage dataStorage;
        private final boolean editorEnvironment;
        private final @Nullable Long environmentId;
        private final InMemoryDataStorage inMemoryDataStorage;
        private final @Nullable Long jobPrincipalId;
        private final @Nullable Long jobPrincipalWorkflowId;
        private final @Nullable Long jobId;
        private final @Nullable PlatformType type;

        private DataImpl(
            DataStorage dataStorage, String componentName, Integer componentVersion, String actionName,
            @Nullable Long jobPrincipalId, @Nullable Long jobPrincipalWorkflowId, @Nullable Long jobId,
            @Nullable String workflowId, CacheManager cacheManager, @Nullable Long environmentId,
            @Nullable PlatformType type, boolean editorEnvironment) {

            this.actionName = actionName;
            this.componentName = componentName;
            this.componentVersion = componentVersion;
            this.dataStorage = dataStorage;
            this.editorEnvironment = editorEnvironment;
            this.environmentId = environmentId;
            this.inMemoryDataStorage = new InMemoryDataStorage(workflowId, cacheManager);
            this.jobId = jobId;
            this.jobPrincipalId = jobPrincipalId;
            this.jobPrincipalWorkflowId = jobPrincipalWorkflowId;
            this.type = type;
        }

        @Override
        public <T> Optional<T> fetch(Scope scope, String key) {
            if (editorEnvironment) {
                return inMemoryDataStorage.fetch(componentName, getDataStorageScope(scope), getScopeId(scope), key);
            }

            return dataStorage.fetch(
                componentName, getDataStorageScope(scope), getScopeId(scope), key,
                Objects.requireNonNull(environmentId), Objects.requireNonNull(type));
        }

        @Override
        public <T> T get(Scope scope, String key) {
            if (editorEnvironment) {
                return inMemoryDataStorage.get(componentName, getDataStorageScope(scope), getScopeId(scope), key);
            }

            return dataStorage.get(
                componentName, getDataStorageScope(scope), getScopeId(scope), key,
                Objects.requireNonNull(environmentId), Objects.requireNonNull(type));
        }

        @Override
        public <T> Map<String, T> getAll(Scope scope) {
            if (editorEnvironment) {
                return inMemoryDataStorage.getAll(componentName, getDataStorageScope(scope), getScopeId(scope));
            }

            return dataStorage.getAll(
                componentName, getDataStorageScope(scope), getScopeId(scope), Objects.requireNonNull(environmentId),
                Objects.requireNonNull(type));
        }

        @Override
        public Void put(Scope scope, String key, Object value) {
            if (editorEnvironment) {
                inMemoryDataStorage.put(componentName, getDataStorageScope(scope), getScopeId(scope), key, value);
            } else {
                dataStorage.put(
                    componentName, getDataStorageScope(scope), getScopeId(scope), key, value,
                    Objects.requireNonNull(environmentId), Objects.requireNonNull(type));
            }

            return null;
        }

        @Override
        public Void remove(Scope scope, String key) {
            if (editorEnvironment) {
                inMemoryDataStorage.delete(componentName, getDataStorageScope(scope), getScopeId(scope), key);
            } else {
                dataStorage.delete(
                    componentName, getDataStorageScope(scope), getScopeId(scope), key,
                    Objects.requireNonNull(environmentId), Objects.requireNonNull(type));
            }

            return null;
        }

        @Override
        public <T> T update(Scope scope, String key, Function<Optional<T>, T> updater) {
            if (editorEnvironment) {
                return inMemoryDataStorage.update(
                    componentName, getDataStorageScope(scope), getScopeId(scope), key, updater);
            }

            return dataStorage.update(
                componentName, getDataStorageScope(scope), getScopeId(scope), key,
                Objects.requireNonNull(environmentId), Objects.requireNonNull(type), updater);
        }

        private DataStorageScope getDataStorageScope(Scope scope) {
            return switch (scope) {
                case CURRENT_EXECUTION -> DataStorageScope.CURRENT_EXECUTION;
                case WORKFLOW -> DataStorageScope.WORKFLOW;
                case PRINCIPAL -> DataStorageScope.PRINCIPAL;
                case ACCOUNT -> DataStorageScope.ACCOUNT;
            };
        }

        private String getScopeId(Scope scope) {
            return Validate.notNull(
                switch (scope) {
                    case CURRENT_EXECUTION -> String.valueOf(jobId);
                    case WORKFLOW -> String.valueOf(jobPrincipalWorkflowId);
                    case PRINCIPAL -> String.valueOf(jobPrincipalId);
                    case ACCOUNT -> "";
                }, "scope");
        }

        public DataStorage dataStorage() {
            return dataStorage;
        }

        public String componentName() {
            return componentName;
        }

        public Integer componentVersion() {
            return componentVersion;
        }

        public String actionName() {
            return actionName;
        }

        public @Nullable Long jobPrincipalId() {
            return jobPrincipalId;
        }

        public @Nullable Long jobPrincipalWorkflowId() {
            return jobPrincipalWorkflowId;
        }

        public @Nullable Long jobId() {
            return jobId;
        }

        public @Nullable Long environmentId() {
            return environmentId;
        }

        public @Nullable PlatformType type() {
            return type;
        }

        public boolean editorEnvironment() {
            return editorEnvironment;
        }

        @Override
        public boolean equals(Object obj) {
            if (obj == this)
                return true;
            if (obj == null || obj.getClass() != this.getClass())
                return false;
            var that = (DataImpl) obj;
            return Objects.equals(this.dataStorage, that.dataStorage) &&
                Objects.equals(this.componentName, that.componentName) &&
                Objects.equals(this.componentVersion, that.componentVersion) &&
                Objects.equals(this.actionName, that.actionName) &&
                Objects.equals(this.jobPrincipalId, that.jobPrincipalId) &&
                Objects.equals(this.jobPrincipalWorkflowId, that.jobPrincipalWorkflowId) &&
                Objects.equals(this.jobId, that.jobId) &&
                Objects.equals(this.environmentId, that.environmentId) &&
                Objects.equals(this.type, that.type) &&
                this.editorEnvironment == that.editorEnvironment;
        }

        @Override
        public int hashCode() {
            return Objects.hash(dataStorage, componentName, componentVersion, actionName, jobPrincipalId,
                jobPrincipalWorkflowId, jobId, environmentId, type, editorEnvironment);
        }

        @Override
        public String toString() {
            return "DataImpl[" +
                "dataStorage=" + dataStorage + ", " +
                "componentName=" + componentName + ", " +
                "componentVersion=" + componentVersion + ", " +
                "actionName=" + actionName + ", " +
                "jobPrincipalId=" + jobPrincipalId + ", " +
                "jobPrincipalWorkflowId=" + jobPrincipalWorkflowId + ", " +
                "jobId=" + jobId + ", " +
                "environmentId=" + environmentId + ", " +
                "type=" + type + ", " +
                "editorEnvironment=" + editorEnvironment + ']';
        }

    }

    private record EventImpl(ApplicationEventPublisher eventPublisher, long taskExecutionId) implements Event {

        @Override
        public void publishActionProgressEvent(int progress) {
            eventPublisher.publishEvent(new TaskProgressedApplicationEvent(taskExecutionId, progress));
        }
    }
}
