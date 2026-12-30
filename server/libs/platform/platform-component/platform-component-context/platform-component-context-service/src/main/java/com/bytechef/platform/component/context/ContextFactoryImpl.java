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

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.datastream.ClusterElementResolverFunction;
import com.bytechef.platform.component.log.EditorLogFileStorage;
import com.bytechef.platform.component.log.LogFileStorage;
import com.bytechef.platform.component.log.LogFileStorageWriter;
import com.bytechef.platform.component.log.TriggerLogFileStorage;
import com.bytechef.platform.component.task.TaskKey;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.tracing.Tracer;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ContextFactoryImpl implements ContextFactory {

    private final ApplicationContext applicationContext;
    private final ObjectProvider<ApprovalTokens> approvalTokensProvider;
    private final CacheManager cacheManager;
    private final DataStorage dataStorage;
    private final EditorLogFileStorage editorLogFileStorage;
    private final EditorTempFileStorage editorTempFileStorage;
    private final ApplicationEventPublisher eventPublisher;
    private final ApplicationProperties.Component.Http httpProperties;
    private final LogFileStorage logFileStorage;
    private final TempFileStorage tempFileStorage;
    private final TriggerLogFileStorage triggerLogFileStorage;
    private final String publicUrl;
    private final Tracer tracer;

    @SuppressFBWarnings("EI")
    public ContextFactoryImpl(
        ApplicationContext applicationContext, ApplicationProperties applicationProperties, CacheManager cacheManager,
        DataStorage dataStorage, EditorLogFileStorage editorLogFileStorage, EditorTempFileStorage editorTempFileStorage,
        ApplicationEventPublisher eventPublisher, ObjectProvider<ApprovalTokens> approvalTokensProvider,
        LogFileStorage logFileStorage, TempFileStorage tempFileStorage, Tracer tracer,
        TriggerLogFileStorage triggerLogFileStorage) {

        this.applicationContext = applicationContext;
        this.approvalTokensProvider = approvalTokensProvider;
        this.cacheManager = cacheManager;
        this.dataStorage = dataStorage;
        this.editorLogFileStorage = editorLogFileStorage;
        this.editorTempFileStorage = editorTempFileStorage;
        this.eventPublisher = eventPublisher;
        this.httpProperties = applicationProperties.getComponent()
            .getHttp();
        this.logFileStorage = logFileStorage;
        this.tempFileStorage = tempFileStorage;
        this.tracer = tracer;
        this.triggerLogFileStorage = triggerLogFileStorage;
        this.publicUrl = applicationProperties.getPublicUrl();
    }

    @Override
    public ActionContext createActionContext(
        String componentName, int componentVersion, String actionName, @Nullable Long jobPrincipalId,
        @Nullable Long jobPrincipalWorkflowId, @Nullable Long jobId, @Nullable Long taskExecutionId,
        @Nullable String workflowId, @Nullable ComponentConnection componentConnection,
        @Nullable Long environmentId, @Nullable PlatformType type, boolean editorEnvironment) {

        return createActionContext(
            componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
            taskExecutionId, workflowId, componentConnection, environmentId, type, editorEnvironment, false, null);
    }

    @Override
    public ActionContext createActionContext(
        String componentName, int componentVersion, String actionName, @Nullable Long jobPrincipalId,
        @Nullable Long jobPrincipalWorkflowId, @Nullable Long jobId, @Nullable Long taskExecutionId,
        @Nullable String workflowId, @Nullable ComponentConnection componentConnection,
        @Nullable Long environmentId, @Nullable PlatformType type, boolean editorEnvironment,
        boolean pausableTestRun, @Nullable TaskKey taskKey) {

        return ActionContextImpl
            .builder(
                componentName, componentVersion, actionName, editorEnvironment, cacheManager, dataStorage,
                eventPublisher, getHttpClientExecutor(editorEnvironment), getTempFileStorage(editorEnvironment),
                approvalTokensProvider.getIfAvailable())
            .componentConnection(componentConnection)
            .environmentId(environmentId)
            .jobId(jobId)
            .jobPrincipalId(jobPrincipalId)
            .jobPrincipalWorkflowId(jobPrincipalWorkflowId)
            .logFileStorageWriter(getLogFileStorageWriter(editorEnvironment))
            .pausableTestRun(pausableTestRun)
            .publicUrl(publicUrl)
            .taskExecutionId(taskExecutionId != null ? taskExecutionId : 0)
            .taskKey(taskKey)
            .type(type)
            .tracer(tracer)
            .workflowId(workflowId)
            .build();
    }

    @Override
    public Context createContext(String componentName, @Nullable ComponentConnection componentConnection) {
        return new ContextImpl(
            componentName, -1, null, componentConnection, false, getHttpClientExecutor(false), tempFileStorage);
    }

    @Override
    public ClusterElementContext createClusterElementContext(
        String componentName, int componentVersion, String clusterElementName,
        @Nullable ComponentConnection componentConnection, boolean editorEnvironment) {

        return createClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection, editorEnvironment, null);
    }

    @Override
    public ClusterElementContext createClusterElementContext(
        String componentName, int componentVersion, String clusterElementName,
        @Nullable ComponentConnection componentConnection, boolean editorEnvironment,
        @Nullable ClusterElementResolverFunction clusterElementResolver) {

        return createClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection, null, editorEnvironment,
            clusterElementResolver);
    }

    @Override
    public ClusterElementContext createClusterElementContext(
        String componentName, int componentVersion, String clusterElementName,
        @Nullable ComponentConnection componentConnection, @Nullable String workflowId, boolean editorEnvironment,
        @Nullable ClusterElementResolverFunction clusterElementResolver) {

        return ClusterElementContextImpl
            .builder(
                componentName, componentVersion, clusterElementName, editorEnvironment, cacheManager, dataStorage,
                eventPublisher, getHttpClientExecutor(editorEnvironment), getTempFileStorage(editorEnvironment))
            .approvalTokens(approvalTokensProvider.getIfAvailable())
            .clusterElementResolver(clusterElementResolver)
            .componentConnection(componentConnection)
            .logFileStorageWriter(getLogFileStorageWriter(editorEnvironment))
            .publicUrl(publicUrl)
            .workflowId(workflowId)
            .build();
    }

    @Override
    public ClusterElementContext createClusterElementContext(
        String componentName, int componentVersion, String clusterElementName,
        @Nullable ComponentConnection componentConnection, @Nullable Long environmentId, @Nullable PlatformType type,
        boolean editorEnvironment) {

        return ClusterElementContextImpl
            .builder(
                componentName, componentVersion, clusterElementName, editorEnvironment, cacheManager, dataStorage,
                eventPublisher, getHttpClientExecutor(editorEnvironment), getTempFileStorage(editorEnvironment))
            .approvalTokens(approvalTokensProvider.getIfAvailable())
            .componentConnection(componentConnection)
            .environmentId(environmentId)
            .logFileStorageWriter(getLogFileStorageWriter(editorEnvironment))
            .publicUrl(publicUrl)
            .type(type)
            .build();
    }

    @Override
    public TriggerContext createTriggerContext(
        String componentName, int componentVersion, String triggerName, @Nullable Long jobPrincipalId,
        @Nullable String workflowUuid, @Nullable ComponentConnection componentConnection, @Nullable Long environmentId,
        @Nullable PlatformType type, boolean editorEnvironment) {

        return createTriggerContext(
            componentName, componentVersion, triggerName, jobPrincipalId, workflowUuid, null, componentConnection,
            environmentId, type, editorEnvironment);
    }

    @Override
    public TriggerContext createTriggerContext(
        String componentName, int componentVersion, String triggerName, @Nullable Long jobPrincipalId,
        @Nullable String workflowUuid, @Nullable String workflowId, @Nullable ComponentConnection componentConnection,
        @Nullable Long environmentId, @Nullable PlatformType type, boolean editorEnvironment) {

        return doCreateTriggerContext(
            componentName, componentVersion, triggerName, jobPrincipalId, workflowUuid, workflowId,
            componentConnection, environmentId, type, editorEnvironment, null);
    }

    @Override
    public TriggerContext createTriggerContext(
        String componentName, int componentVersion, String triggerName, @Nullable Long jobPrincipalId,
        @Nullable String workflowUuid, @Nullable ComponentConnection componentConnection, @Nullable Long environmentId,
        @Nullable PlatformType type, boolean editorEnvironment, @Nullable Long triggerExecutionId) {

        return doCreateTriggerContext(
            componentName, componentVersion, triggerName, jobPrincipalId, workflowUuid, null, componentConnection,
            environmentId, type, editorEnvironment, triggerExecutionId);
    }

    private TriggerContext doCreateTriggerContext(
        String componentName, int componentVersion, String triggerName, @Nullable Long jobPrincipalId,
        @Nullable String workflowUuid, @Nullable String workflowId, @Nullable ComponentConnection componentConnection,
        @Nullable Long environmentId, @Nullable PlatformType type, boolean editorEnvironment,
        @Nullable Long triggerExecutionId) {

        return TriggerContextImpl
            .builder(
                componentName, componentVersion, triggerName, editorEnvironment, cacheManager, dataStorage,
                getHttpClientExecutor(editorEnvironment), getTempFileStorage(editorEnvironment))
            .componentConnection(componentConnection)
            .environmentId(environmentId)
            .jobPrincipalId(jobPrincipalId)
            .logFileStorageWriter(triggerExecutionId == null ? null : triggerLogFileStorage)
            .triggerExecutionId(triggerExecutionId)
            .type(type)
            .workflowId(workflowId)
            .workflowUuid(workflowUuid)
            .build();
    }

    private TempFileStorage getTempFileStorage(boolean editorEnvironment) {
        if (editorEnvironment) {
            return editorTempFileStorage;
        }

        return tempFileStorage;
    }

    private HttpClientExecutor getHttpClientExecutor(boolean editorEnvironment) {
        return new HttpClientExecutor(applicationContext, httpProperties, getTempFileStorage(editorEnvironment));
    }

    private LogFileStorageWriter getLogFileStorageWriter(boolean editorEnvironment) {
        if (editorEnvironment) {
            return editorLogFileStorage;
        }

        return logFileStorage;
    }
}
