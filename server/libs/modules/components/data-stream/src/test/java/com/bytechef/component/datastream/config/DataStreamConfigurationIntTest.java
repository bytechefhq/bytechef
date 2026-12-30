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

import static com.bytechef.component.datastream.constant.DataStreamConstants.CLUSTER_ELEMENT_NAME;
import static com.bytechef.component.datastream.constant.DataStreamConstants.INPUT_PARAMETERS;
import static com.bytechef.component.datastream.constant.DataStreamConstants.TENANT_ID;
import static com.bytechef.component.definition.datastream.ItemReader.SOURCE;
import static com.bytechef.component.definition.datastream.ItemWriter.DESTINATION;
import static com.bytechef.platform.configuration.constant.WorkflowExtConstants.COMPONENT_NAME;
import static com.bytechef.platform.configuration.constant.WorkflowExtConstants.COMPONENT_VERSION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.datastream.listener.DataStreamJobExecutionListener;
import com.bytechef.component.definition.datastream.ItemReader;
import com.bytechef.component.definition.datastream.ItemWriter;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameter;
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
@ExtendWith(ObjectMapperSetupExtension.class)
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
    void testRunIsStoredAsFailedWhenTheDestinationIsNotSaved() throws Exception {
        ItemReader itemReader = mock(ItemReader.class);
        ItemWriter itemWriter = mock(ItemWriter.class);

        when(itemReader.read()).thenReturn(Map.of("id", 1), (Map<String, Object>) null);
        doThrow(new IllegalStateException("Upload rejected")).when(itemWriter)
            .close();

        ClusterElementDefinitionService clusterElementDefinitionService = applicationContext.getBean(
            ClusterElementDefinitionService.class);

        when(clusterElementDefinitionService.getClusterElement("test", 1, "reader")).thenReturn(itemReader);
        when(clusterElementDefinitionService.getClusterElement("test", 1, "writer")).thenReturn(itemWriter);

        JobParameters jobParameters = new JobParameters(
            Set.of(
                new JobParameter<>(SOURCE.name(), createClusterElementMap("reader"), Map.class),
                new JobParameter<>(DESTINATION.name(), createClusterElementMap("writer"), Map.class),
                new JobParameter<>(TENANT_ID, "public", String.class),
                new JobParameter<>(MetadataConstants.EDITOR_ENVIRONMENT, false, Boolean.class)));

        JobOperator jobOperator = applicationContext.getBean(JobOperator.class);

        JobExecution jobExecution = jobOperator.start(applicationContext.getBean(Job.class), jobParameters);

        assertThat(jobExecution.getAllFailureExceptions()).extracting(Throwable::getMessage)
            .containsExactly(
                "The destination was not closed correctly, so the last rows may not be saved: Upload rejected");
        assertThat(jdbcTemplate.queryForList("SELECT STATUS FROM BATCH_STEP_EXECUTION", String.class))
            .containsExactly("FAILED");
        assertThat(jdbcTemplate.queryForList("SELECT STATUS FROM BATCH_JOB_EXECUTION", String.class))
            .containsExactly("FAILED");

        verify(itemWriter).close();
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

    private static Map<String, Object> createClusterElementMap(String clusterElementName) {
        return Map.of(
            COMPONENT_NAME, "test", COMPONENT_VERSION, 1, CLUSTER_ELEMENT_NAME, clusterElementName, INPUT_PARAMETERS,
            Map.of());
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
