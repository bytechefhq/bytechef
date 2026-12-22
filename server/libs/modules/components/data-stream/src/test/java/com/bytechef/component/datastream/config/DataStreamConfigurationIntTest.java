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

package com.bytechef.component.datastream.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.component.datastream.listener.DataStreamJobExecutionListener;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntUnaryOperator;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
class DataStreamConfigurationIntTest {

    private static final String CHANGELOG_PATH = "config/liquibase/changelog/batch/";
    private static final String JOB_NAME = "dataStreamJob";
    private static final PostgreSQLContainer<?> POSTGRESQL_CONTAINER = new PostgreSQLContainer<>("postgres:16-alpine");
    private static final int ROUND_COUNT = 25;
    private static final int RUN_COUNT = 8;

    private static AnnotationConfigApplicationContext applicationContext;
    private static JdbcTemplate jdbcTemplate;
    private static JobRepository jobRepository;

    @BeforeAll
    static void beforeAll() {
        POSTGRESQL_CONTAINER.start();

        DataSource dataSource = new DriverManagerDataSource(
            POSTGRESQL_CONTAINER.getJdbcUrl(), POSTGRESQL_CONTAINER.getUsername(), POSTGRESQL_CONTAINER.getPassword());

        ResourceDatabasePopulator resourceDatabasePopulator = new ResourceDatabasePopulator(
            new ClassPathResource(CHANGELOG_PATH + "batch_postgres.sql"),
            new ClassPathResource(CHANGELOG_PATH + "migration-postgresql_6.0.sql"));

        resourceDatabasePopulator.execute(dataSource);

        applicationContext = new AnnotationConfigApplicationContext();

        applicationContext.registerBean("dataSource", DataSource.class, () -> dataSource);
        applicationContext.registerBean(
            "transactionManager", DataSourceTransactionManager.class,
            () -> new DataSourceTransactionManager(dataSource));
        applicationContext.registerBean(ObjectMapper.class, () -> new ObjectMapper());
        applicationContext.registerBean(
            ClusterElementDefinitionService.class, () -> mock(ClusterElementDefinitionService.class));
        applicationContext.registerBean(ContextFactory.class, () -> mock(ContextFactory.class));
        applicationContext.registerBean(
            DataStreamJobExecutionListener.class, () -> new DataStreamJobExecutionListener());
        applicationContext.register(DataStreamConfiguration.class);

        applicationContext.refresh();

        jdbcTemplate = new JdbcTemplate(dataSource);
        jobRepository = applicationContext.getBean(JobRepository.class);
    }

    @AfterAll
    static void afterAll() {
        if (applicationContext != null) {
            applicationContext.close();
        }

        POSTGRESQL_CONTAINER.stop();
    }

    @BeforeEach
    void beforeEach() {
        jdbcTemplate.execute("TRUNCATE TABLE BATCH_JOB_INSTANCE CASCADE");
    }

    @Test
    void testRunsStartedTogetherAreAllCreated() throws Exception {
        for (int round = 0; round < ROUND_COUNT; round++) {
            int firstJobId = round * RUN_COUNT;

            assertThat(createRunsTogether(run -> firstJobId + run)).isEmpty();
        }

        assertThat(countJobInstances()).isEqualTo(ROUND_COUNT * RUN_COUNT);
    }

    @Test
    void testSameRunStartedTogetherIsCreatedOnce() throws Exception {
        assertThat(createRunsTogether(run -> 1)).hasSize(RUN_COUNT - 1);

        assertThat(countJobInstances()).isEqualTo(1);
    }

    @Test
    void testStartedJobKeepsItsParameters() throws Exception {
        JobOperator jobOperator = applicationContext.getBean(JobOperator.class);
        Job job = applicationContext.getBean(JOB_NAME, Job.class);

        for (long jobId = 1; jobId <= 2; jobId++) {
            JobParameters jobParameters = new JobParametersBuilder()
                .addLong("jobId", jobId)
                .toJobParameters();

            JobExecution jobExecution = jobOperator.start(job, jobParameters);

            assertThat(jobExecution.getJobParameters()).isEqualTo(jobParameters);
            assertThat(jobExecution.getStepExecutions()).hasSize(1);
        }

        assertThat(countJobInstances()).isEqualTo(2);
    }

    private static List<Throwable> createRunsTogether(IntUnaryOperator jobIdOperator) throws InterruptedException {
        CyclicBarrier cyclicBarrier = new CyclicBarrier(RUN_COUNT);
        List<Callable<Void>> callables = new ArrayList<>();

        for (int run = 0; run < RUN_COUNT; run++) {
            long jobId = jobIdOperator.applyAsInt(run);

            callables.add(() -> {
                cyclicBarrier.await();

                createRun(jobId);

                return null;
            });
        }

        List<Throwable> failures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(RUN_COUNT)) {
            List<Future<Void>> futures = executorService.invokeAll(callables);

            for (Future<Void> future : futures) {
                try {
                    future.get();
                } catch (ExecutionException executionException) {
                    failures.add(executionException.getCause());
                }
            }
        }

        return failures;
    }

    private static void createRun(long jobId) {
        JobParameters jobParameters = new JobParametersBuilder()
            .addLong("jobId", jobId)
            .toJobParameters();

        JobInstance jobInstance = jobRepository.createJobInstance(JOB_NAME, jobParameters);

        jobRepository.createJobExecution(jobInstance, jobParameters, new ExecutionContext());
    }

    private static Integer countJobInstances() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM BATCH_JOB_INSTANCE", Integer.class);
    }
}
