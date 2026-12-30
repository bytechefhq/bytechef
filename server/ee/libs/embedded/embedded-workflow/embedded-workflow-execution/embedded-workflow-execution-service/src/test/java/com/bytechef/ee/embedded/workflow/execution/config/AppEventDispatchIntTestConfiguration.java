/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.config;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.facade.JobFacadeImpl;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.instance.accessor.IntegrationJobPrincipalAccessor;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowServiceImpl;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacadeImpl;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventJobFacadeImpl;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventDispatchServiceImpl;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventRequestServiceImpl;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.message.event.listener.MessageEventListener;
import com.bytechef.message.route.MessageRoute;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.JobRunLimiter;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacadeImpl;
import com.zaxxer.hikari.HikariDataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Adds the job facades, the integration principal accessor and the message event listener to
 * {@link EmbeddedWorkflowExecutionIntTestConfiguration}. The listener sends to a broker that only records.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@EnableConfigurationProperties(ApplicationProperties.class)
@Import({
    AppEventDispatchFacadeImpl.class, AppEventDispatchIntTestFixture.class, AppEventDispatchServiceImpl.class,
    AppEventJobFacadeImpl.class, AppEventRequestServiceImpl.class, EmbeddedWorkflowExecutionIntTestConfiguration.class,
    IntegrationInstanceConfigurationWorkflowServiceImpl.class, IntegrationInstanceWorkflowServiceImpl.class,
    IntegrationJobPrincipalAccessor.class, JobPrincipalAccessorRegistry.class, JobRunLimiter.class,
    PrincipalJobFacadeImpl.class
})
public class AppEventDispatchIntTestConfiguration {

    @Bean
    static CommitResponseLosingBeanPostProcessor commitResponseLosingBeanPostProcessor() {
        return new CommitResponseLosingBeanPostProcessor();
    }

    @Bean
    JobFacade jobFacade(
        ApplicationEventPublisher eventPublisher, ContextService contextService, JobService jobService,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage, WorkflowService workflowService) {

        return new JobFacadeImpl(
            eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);
    }

    @Bean
    RecordingMessageBroker messageBroker(DataSource dataSource) {
        return new RecordingMessageBroker(dataSource);
    }

    @Bean
    MessageEventListener messageEventListener(MessageBroker messageBroker) {
        return new MessageEventListener(messageBroker, List.of());
    }

    /**
     * Records the messages. For a start event it also records whether another database connection sees the job.
     */
    public static class RecordingMessageBroker implements MessageBroker {

        private final DataSource dataSource;
        private final List<JobStatusApplicationEvent> jobStatusApplicationEvents = new CopyOnWriteArrayList<>();
        private volatile boolean startJobEventsLost;
        private final List<RecordedStart> recordedStarts = new CopyOnWriteArrayList<>();

        RecordingMessageBroker(DataSource dataSource) {
            this.dataSource = dataSource;
        }

        public void clear() {
            jobStatusApplicationEvents.clear();
            recordedStarts.clear();

            startJobEventsLost = false;
        }

        public List<Long> getCreatedStatusJobIds() {
            return jobStatusApplicationEvents.stream()
                .map(JobStatusApplicationEvent::getJobId)
                .toList();
        }

        public List<RecordedStart> getRecordedStarts() {
            return List.copyOf(recordedStarts);
        }

        @Override
        public void send(MessageRoute messageRoute, Object message) {
            if (message instanceof JobStatusApplicationEvent jobStatusApplicationEvent) {
                jobStatusApplicationEvents.add(jobStatusApplicationEvent);
            } else if (message instanceof StartJobEvent startJobEvent && !startJobEventsLost) {
                recordedStarts.add(
                    new RecordedStart(startJobEvent.getJobId(), isJobCommitted(startJobEvent.getJobId())));
            }
        }

        public void setStartJobEventsLost(boolean startJobEventsLost) {
            this.startJobEventsLost = startJobEventsLost;
        }

        private boolean isJobCommitted(long jobId) {
            try (Connection connection = dataSource.getConnection();
                PreparedStatement preparedStatement = connection.prepareStatement(
                    "SELECT id FROM job WHERE id = ?")) {

                preparedStatement.setLong(1, jobId);

                try (ResultSet resultSet = preparedStatement.executeQuery()) {
                    return resultSet.next();
                }
            } catch (SQLException sqlException) {
                throw new IllegalStateException(sqlException);
            }
        }
    }

    public record RecordedStart(long jobId, boolean jobCommitted) {
    }

    /**
     * Gives the connection pool driver connections whose next commit, after {@link #loseNextCommitResponse()}, succeeds
     * and then reports that the connection was lost.
     */
    public static class CommitResponseLosingBeanPostProcessor implements BeanPostProcessor {

        private final AtomicBoolean nextCommitResponseLost = new AtomicBoolean();

        public void loseNextCommitResponse() {
            nextCommitResponseLost.set(true);
        }

        @Override
        public Object postProcessAfterInitialization(Object bean, String beanName) {
            if (bean instanceof HikariDataSource hikariDataSource) {
                hikariDataSource.setDataSource(
                    new DriverManagerDataSource(
                        hikariDataSource.getJdbcUrl(), hikariDataSource.getUsername(),
                        hikariDataSource.getPassword()) {

                        @Override
                        protected Connection getConnectionFromDriver(Properties properties) throws SQLException {
                            return wrap(super.getConnectionFromDriver(properties));
                        }
                    });
            }

            return bean;
        }

        private Connection wrap(Connection connection) {
            return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[] {
                    Connection.class
                },
                (proxy, method, arguments) -> {
                    Object result;

                    try {
                        result = method.invoke(connection, arguments);
                    } catch (InvocationTargetException invocationTargetException) {
                        throw invocationTargetException.getTargetException();
                    }

                    if ("commit".equals(method.getName()) && nextCommitResponseLost.compareAndSet(true, false)) {
                        throw new SQLException("connection lost during the commit", "08006");
                    }

                    return result;
                });
        }
    }
}
