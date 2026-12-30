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

package com.bytechef.platform.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.workflow.execution.config.RunLimitIntTestConfiguration;
import com.bytechef.platform.workflow.execution.repository.PrincipalJobRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = RunLimitIntTestConfiguration.class)
class RunLimitIntTest extends AbstractRunLimitIntTest {

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private PrincipalJobRepository principalJobRepository;

    @Test
    void testTenantsShareNeitherTheLockNorTheCount() throws Exception {
        jdbcTemplate.execute("CREATE SCHEMA other_tenant");
        jdbcTemplate.execute("CREATE TABLE other_tenant.job (LIKE public.job INCLUDING ALL)");
        jdbcTemplate.execute("CREATE TABLE other_tenant.principal_job (LIKE public.principal_job INCLUDING ALL)");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            transactionTemplate.executeWithoutResult(transactionStatus -> {
                insertActiveRun();

                principalJobRepository.lockActiveRuns();

                assertThat(hasActiveRuns()).isTrue();

                Future<Boolean> otherTenantFuture = executorService.submit(() -> lockAndCount("other_tenant"));

                assertThat(getResult(otherTenantFuture)).isFalse();

                Future<Boolean> sameTenantFuture = executorService.submit(() -> lockAndCount("public"));

                assertThatThrownBy(() -> getResult(sameTenantFuture))
                    .hasRootCauseMessage("ERROR: canceling statement due to lock timeout");

                transactionStatus.setRollbackOnly();
            });
        } finally {
            jdbcTemplate.execute("DROP SCHEMA other_tenant CASCADE");
        }
    }

    private static Boolean getResult(Future<Boolean> future) {
        try {
            return future.get();
        } catch (ExecutionException executionException) {
            if (executionException.getCause() instanceof DataAccessException dataAccessException) {
                throw dataAccessException;
            }

            throw new IllegalStateException(executionException);
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }

    private boolean hasActiveRuns() {
        Instant now = Instant.now();

        return principalJobRepository.hasMoreActiveRunsThan(0, now.minusSeconds(3600), now.minusSeconds(3600));
    }

    private void insertActiveRun() {
        jdbcTemplate.update(
            """
                INSERT INTO job (
                    workflow_id, status, current_task, priority, created_date, created_by, last_modified_date,
                    last_modified_by, version
                ) VALUES ('wf-99', 1, -1, 0, now(), 'test', now() + interval '1 day', 'test', 0)
                """);
        jdbcTemplate.update("INSERT INTO principal_job (job_id, principal_id, type) SELECT id, 7, 0 FROM job");
    }

    private Boolean lockAndCount(String schema) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        return transactionTemplate.execute(transactionStatus -> {
            jdbcTemplate.queryForList("SELECT set_config('search_path', ?, true)", schema);
            jdbcTemplate.execute("SET LOCAL lock_timeout TO '2s'");

            principalJobRepository.lockActiveRuns();

            return hasActiveRuns();
        });
    }
}
