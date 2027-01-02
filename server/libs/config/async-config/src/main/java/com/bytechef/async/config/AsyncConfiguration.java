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

package com.bytechef.async.config;

import com.bytechef.classloader.util.ClassLoaderUtils;
import com.bytechef.tenant.concurrent.TenantTaskDecorator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.concurrent.Executor;
import org.jspecify.annotations.NonNull;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.aop.interceptor.SimpleAsyncUncaughtExceptionHandler;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.task.TaskExecutionProperties;
import org.springframework.boot.thread.Threading;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.task.TaskDecorator;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.ClassUtils;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * @author Ivica Cardic
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfiguration implements AsyncConfigurer {

    public static final String APP_CHAT_EXECUTOR = "appChatExecutor";
    public static final String APP_EXECUTOR = "appExecutor";
    public static final String DISCORD_GATEWAY_EXECUTOR = "discordGatewayExecutor";
    public static final String MESSAGE_EVENT_EXECUTOR = "messageEventExecutor";
    public static final String TASK_EXECUTOR = "taskExecutor";
    public static final String TEST_RUN_EXECUTOR = "testRunExecutor";
    public static final String WEBHOOK_DELIVERY_EXECUTOR = "webhookDeliveryExecutor";
    public static final String WORKER_EXECUTOR = "workerExecutor";
    public static final String SYNC_WORKER_EXECUTOR = "syncWorkerExecutor";

    private static final String APP_CONCURRENCY_PROPERTY = "bytechef.app.execution.concurrency-limit";
    private static final int DEFAULT_SYNC_WORKER_CONCURRENCY = 5;
    private static final int DEFAULT_WORKER_CONCURRENCY = 10;
    private static final String SYNC_WORKER_CONCURRENCY_PROPERTY = "bytechef.worker.task.sync-concurrency-limit";
    private static final Duration WEBHOOK_DELIVERY_TERMINATION_TIMEOUT = Duration.ofSeconds(10);
    private static final String WORKER_CONCURRENCY_PROPERTY = "bytechef.worker.task.subscriptions.default";

    private final Environment environment;
    private final TaskDecorator taskDecorator;
    private final TaskExecutionProperties taskExecutionProperties;

    @SuppressFBWarnings("EI")
    public AsyncConfiguration(
        ContextPropagatingTaskDecorator contextPropagatingTaskDecorator, Environment environment,
        TaskExecutionProperties taskExecutionProperties) {

        ClassLoader classLoader = ClassUtils.getDefaultClassLoader();
        TenantTaskDecorator tenantTaskDecorator = new TenantTaskDecorator();

        this.environment = environment;
        this.taskDecorator = runnable -> {
            Runnable decoratedRunnable = tenantTaskDecorator.decorate(
                contextPropagatingTaskDecorator.decorate(runnable));

            return () -> ClassLoaderUtils.runWithClassLoader(classLoader, decoratedRunnable);
        };
        this.taskExecutionProperties = taskExecutionProperties;
    }

    @Override
    @Bean(name = TASK_EXECUTOR)
    @Primary
    public AsyncTaskExecutor getAsyncExecutor() {
        TaskExecutionProperties.Simple simple = taskExecutionProperties.getSimple();

        Integer concurrencyLimit = simple.getConcurrencyLimit();

        return createExecutor(
            taskExecutionProperties.getThreadNamePrefix(),
            concurrencyLimit == null ? SimpleAsyncTaskExecutor.UNBOUNDED_CONCURRENCY : concurrencyLimit);
    }

    @Bean(name = APP_CHAT_EXECUTOR)
    AsyncTaskExecutor appChatExecutor() {
        return createExecutor("app-chat-", SimpleAsyncTaskExecutor.UNBOUNDED_CONCURRENCY);
    }

    /**
     * The lane of the actions, tools and proxy calls apps request. Registered only when its limit is configured, so the
     * deployments (Spring Boot applications) that never run them do not need the property.
     */
    @Bean(name = APP_EXECUTOR)
    @ConditionalOnProperty(APP_CONCURRENCY_PROPERTY)
    AsyncTaskExecutor appExecutor() {
        int concurrencyLimit = environment.getRequiredProperty(APP_CONCURRENCY_PROPERTY, Integer.class);

        if (concurrencyLimit < 1) {
            throw new IllegalStateException(
                APP_CONCURRENCY_PROPERTY + " must be a positive number, but was " + concurrencyLimit);
        }

        return createExecutor("app-", concurrencyLimit);
    }

    @Bean(name = DISCORD_GATEWAY_EXECUTOR)
    AsyncTaskExecutor discordGatewayExecutor() {
        SimpleAsyncTaskExecutor executor = createExecutor(
            "discord-gateway-", SimpleAsyncTaskExecutor.UNBOUNDED_CONCURRENCY);

        executor.setCancelRemainingTasksOnClose(true);

        return executor;
    }

    @Bean(name = MESSAGE_EVENT_EXECUTOR)
    AsyncTaskExecutor messageEventExecutor() {
        return createExecutor("message-event-", SimpleAsyncTaskExecutor.UNBOUNDED_CONCURRENCY);
    }

    @Bean(name = SYNC_WORKER_EXECUTOR)
    AsyncTaskExecutor syncWorkerExecutor() {
        int concurrencyLimit = environment.getProperty(
            SYNC_WORKER_CONCURRENCY_PROPERTY, Integer.class, DEFAULT_SYNC_WORKER_CONCURRENCY);

        return createExecutor("sync-worker-", concurrencyLimit);
    }

    @Bean(name = TEST_RUN_EXECUTOR)
    AsyncTaskExecutor testRunExecutor() {
        return createExecutor("test-run-", SimpleAsyncTaskExecutor.UNBOUNDED_CONCURRENCY);
    }

    @Bean(name = WEBHOOK_DELIVERY_EXECUTOR)
    AsyncTaskExecutor webhookDeliveryExecutor() {
        SimpleAsyncTaskExecutor executor = createExecutor(
            "webhook-delivery-", SimpleAsyncTaskExecutor.UNBOUNDED_CONCURRENCY);

        executor.setCancelRemainingTasksOnClose(true);
        executor.setTaskTerminationTimeout(WEBHOOK_DELIVERY_TERMINATION_TIMEOUT.toMillis());

        return executor;
    }

    @Bean(name = WORKER_EXECUTOR)
    AsyncTaskExecutor workerExecutor() {
        int concurrencyLimit = environment.getProperty(
            WORKER_CONCURRENCY_PROPERTY, Integer.class, DEFAULT_WORKER_CONCURRENCY);

        return createExecutor("worker-", concurrencyLimit);
    }

    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return new SimpleAsyncUncaughtExceptionHandler();
    }

    @Bean
    protected WebMvcConfigurer webMvcConfigurer(@Qualifier(TASK_EXECUTOR) Executor executor) {
        return new WebMvcConfigurer() {

            @Override
            public void configureAsyncSupport(@NonNull AsyncSupportConfigurer configurer) {
                configurer.setTaskExecutor((AsyncTaskExecutor) executor);
            }
        };
    }

    SimpleAsyncTaskExecutor createExecutor(String threadNamePrefix, int concurrencyLimit) {
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor(threadNamePrefix);

        executor.setConcurrencyLimit(concurrencyLimit);
        executor.setTaskDecorator(taskDecorator);
        executor.setVirtualThreads(Threading.VIRTUAL.isActive(environment));

        return executor;
    }
}
