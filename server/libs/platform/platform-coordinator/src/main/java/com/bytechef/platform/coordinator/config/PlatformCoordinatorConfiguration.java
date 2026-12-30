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

package com.bytechef.platform.coordinator.config;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.coordinator.event.listener.TaskHeartbeatApplicationEventListener;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.cache.SharedCaches;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Workflow.Execution.DataCleanup;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.coordinator.event.listener.ExecutionDataJobCompletionListener;
import com.bytechef.platform.coordinator.event.listener.ExecutionDataJobDeletionListener;
import com.bytechef.platform.coordinator.event.listener.NotificationJobStatusApplicationEventListener;
import com.bytechef.platform.coordinator.event.listener.SseStreamApplicationEventListener;
import com.bytechef.platform.coordinator.event.listener.StoppedWaitApplicationEventListener;
import com.bytechef.platform.coordinator.event.listener.SuspendedTaskStateJobDeletionListener;
import com.bytechef.platform.coordinator.event.listener.WebhookJobStatusApplicationEventListener;
import com.bytechef.platform.coordinator.event.listener.WebhookTaskStartedApplicationEventListener;
import com.bytechef.platform.coordinator.metrics.JobExecutionCounter;
import com.bytechef.platform.coordinator.monitor.ApprovalExpiryMonitor;
import com.bytechef.platform.coordinator.monitor.ExecutionDataMonitor;
import com.bytechef.platform.coordinator.monitor.LostTaskMonitor;
import com.bytechef.platform.coordinator.notification.NotificationHandlerContexts;
import com.bytechef.platform.coordinator.notification.NotificationThrottle;
import com.bytechef.platform.coordinator.task.dispatcher.TaskPathTaskDispatcherPreSendProcessor;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.notification.delivery.WebhookDeliveryService;
import com.bytechef.platform.notification.handler.NotificationHandlerRegistry;
import com.bytechef.platform.notification.handler.NotificationSenderRegistry;
import com.bytechef.platform.notification.service.NotificationService;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Matija Petanjek
 */
@Configuration
@ConditionalOnCoordinator
public class PlatformCoordinatorConfiguration {

    private final Duration failureNotificationThrottleWindow;
    private final JobService jobService;
    private final NotificationHandlerRegistry notificationHandlerRegistry;
    private final NotificationSenderRegistry notificationSenderRegistry;
    private final NotificationService notificationService;
    private final String publicUrl;

    @SuppressFBWarnings("EI")
    public PlatformCoordinatorConfiguration(
        ApplicationProperties applicationProperties, JobService jobService,
        NotificationHandlerRegistry notificationHandlerRegistry, NotificationSenderRegistry notificationSenderRegistry,
        NotificationService notificationService) {

        ApplicationProperties.Mail mail = applicationProperties.getMail();

        Duration throttleWindow = mail.getFailureNotificationThrottleWindow();

        this.failureNotificationThrottleWindow = throttleWindow == null ? Duration.ZERO : throttleWindow;
        this.jobService = jobService;
        this.notificationHandlerRegistry = notificationHandlerRegistry;
        this.notificationSenderRegistry = notificationSenderRegistry;
        this.notificationService = notificationService;
        this.publicUrl = applicationProperties.getPublicUrl();
    }

    @Bean
    @ConditionalOnProperty(name = "bytechef.observability.metrics.enabled", havingValue = "true")
    JobExecutionCounter jobExecutionCounter(MeterRegistry meterRegistry) {
        return new JobExecutionCounter(meterRegistry);
    }

    @Bean
    WebhookJobStatusApplicationEventListener webhookJobStatusApplicationEventListener(
        WebhookDeliveryService webhookDeliveryService) {

        return new WebhookJobStatusApplicationEventListener(jobService, webhookDeliveryService);
    }

    @Bean
    WebhookTaskStartedApplicationEventListener taskStartedWebhookEventListener(
        WebhookDeliveryService webhookDeliveryService) {

        return new WebhookTaskStartedApplicationEventListener(jobService, webhookDeliveryService);
    }

    @Bean
    NotificationHandlerContexts notificationHandlerContexts(
        EnvironmentService environmentService, JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry,
        PrincipalJobService principalJobService, TaskExecutionService taskExecutionService,
        WorkflowService workflowService) {

        return new NotificationHandlerContexts(
            environmentService, jobPrincipalAccessorRegistry, principalJobService, publicUrl, taskExecutionService,
            workflowService);
    }

    @Bean
    NotificationJobStatusApplicationEventListener jobStatusApplicationEventListener(
        Optional<JobExecutionCounter> jobExecutionCounter, NotificationHandlerContexts notificationHandlerContexts,
        NotificationThrottle notificationThrottle) {

        return new NotificationJobStatusApplicationEventListener(
            jobExecutionCounter.orElse(null), jobService, notificationHandlerContexts, notificationHandlerRegistry,
            notificationSenderRegistry, notificationService, notificationThrottle);
    }

    @Bean
    NotificationThrottle notificationThrottle(ObjectProvider<CacheManager> cacheManagerObjectProvider) {
        return new NotificationThrottle(
            cacheManagerObjectProvider.getIfAvailable(), failureNotificationThrottleWindow);
    }

    @Bean
    SharedCaches notificationThrottleSharedCaches() {
        if (!failureNotificationThrottleWindow.isPositive()) {
            return SharedCaches.of();
        }

        return SharedCaches.of(NotificationThrottle.CLAIM_CACHE, NotificationThrottle.SUPPRESSED_COUNT_CACHE)
            .withTimeToLive(NotificationThrottle.CLAIM_CACHE, failureNotificationThrottleWindow)
            .withTimeToLive(
                NotificationThrottle.SUPPRESSED_COUNT_CACHE, failureNotificationThrottleWindow.multipliedBy(2));
    }

    @Bean
    @ConditionalOnProperty(
        name = "bytechef.workflow.execution.approval-expiry.enabled", havingValue = "true", matchIfMissing = true)
    ApprovalExpiryMonitor approvalExpiryMonitor(
        ApplicationEventPublisher eventPublisher, ObjectProvider<MeterRegistry> meterRegistryObjectProvider,
        TaskExecutionService taskExecutionService,
        ObjectProvider<TaskStateFacade> taskStateServiceObjectProvider, TenantService tenantService,
        JobResumeFacade jobResumeFacade) {

        return new ApprovalExpiryMonitor(
            eventPublisher, jobService, meterRegistryObjectProvider, taskExecutionService,
            taskStateServiceObjectProvider.getIfAvailable(), tenantService, jobResumeFacade);
    }

    @Bean
    @ConditionalOnProperty(
        name = "bytechef.workflow.execution.lost-task.enabled", havingValue = "true", matchIfMissing = true)
    LostTaskMonitor lostTaskMonitor(
        ApplicationEventPublisher eventPublisher, TaskExecutionService taskExecutionService,
        TaskHeartbeatApplicationEventListener taskHeartbeatApplicationEventListener, TenantService tenantService) {

        return new LostTaskMonitor(
            eventPublisher, taskExecutionService, taskHeartbeatApplicationEventListener, tenantService);
    }

    @Bean
    @ConditionalOnProperty(name = "bytechef.workflow.execution.data-cleanup.enabled", havingValue = "true")
    ExecutionDataMonitor executionDataMonitor(
        ApplicationProperties applicationProperties, ObjectProvider<DataStorage> dataStorageObjectProvider,
        TenantService tenantService) {

        DataCleanup dataCleanup = applicationProperties.getWorkflow()
            .getExecution()
            .getDataCleanup();

        return new ExecutionDataMonitor(
            dataStorageObjectProvider.getIfAvailable(), jobService, Duration.ofDays(dataCleanup.getRetentionDays()),
            tenantService);
    }

    @Bean
    TaskPathTaskDispatcherPreSendProcessor taskPathTaskDispatcherPreSendProcessor(
        JobFacade jobFacade, TaskExecutionService taskExecutionService) {

        return new TaskPathTaskDispatcherPreSendProcessor(jobFacade, taskExecutionService);
    }

    @Bean
    ExecutionDataJobCompletionListener executionDataJobCompletionListener(
        ObjectProvider<DataStorage> dataStorageObjectProvider) {

        return new ExecutionDataJobCompletionListener(dataStorageObjectProvider.getIfAvailable(), jobService);
    }

    @Bean
    ExecutionDataJobDeletionListener executionDataJobDeletionListener(
        ObjectProvider<DataStorage> dataStorageObjectProvider) {

        return new ExecutionDataJobDeletionListener(dataStorageObjectProvider.getIfAvailable());
    }

    @Bean
    SuspendedTaskStateJobDeletionListener suspendedTaskStateJobDeletionListener(
        ObjectProvider<TaskStateFacade> taskStateServiceObjectProvider) {

        return new SuspendedTaskStateJobDeletionListener(taskStateServiceObjectProvider.getIfAvailable());
    }

    @Bean
    SseStreamApplicationEventListener sseStreamApplicationEventListener(
        JobService jobService, MessageBroker messageBroker, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage) {

        return new SseStreamApplicationEventListener(jobService, messageBroker, taskExecutionService, taskFileStorage);
    }

    @Bean
    StoppedWaitApplicationEventListener stoppedWaitApplicationEventListener(
        ApplicationEventPublisher eventPublisher, JobService jobService,
        ObjectProvider<TaskStateFacade> taskStateFacadeObjectProvider) {

        return new StoppedWaitApplicationEventListener(
            eventPublisher, jobService, taskStateFacadeObjectProvider.getIfAvailable());
    }
}
