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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.ee.tenant.monitor.TenantPurgeMonitor;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.coordinator.monitor.ApprovalExpiryMonitor;
import com.bytechef.platform.workflow.execution.ApprovalId;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.exception.InactiveTenantException;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.service.TenantService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.CookieStore;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Deletes a tenant in the whole monolith, from the request of its administrator to the purge of its data. The state of
 * the database is checked on a connection that does not go through the data source of the application, because that one
 * refuses the tenant.
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "bytechef.ai.vectorstore.pgvector.dimensions=768", "bytechef.edition=EE", "bytechef.tenant.mode=MULTI",
        "bytechef.tenant.deletion.grace-period=10d", "spring.quartz.scheduler-name=tenantDeletionScheduler"
    })
@Import(TenantDeletionIntTest.TenantDeletionIntTestConfiguration.class)
@Testcontainers
@SuppressFBWarnings({
    "HARD_CODE_PASSWORD", "SQL_INJECTION_SPRING_JDBC"
})
class TenantDeletionIntTest {

    private static final String PASSWORD = "Password1";

    @Container
    private static final PostgreSQLContainer<?> postgreSQLContainer = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ApprovalExpiryMonitor approvalExpiryMonitor;

    @Autowired
    private ApprovalTokens approvalTokens;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobResumeFacade jobResumeFacade;

    @LocalServerPort
    private int port;

    @Autowired
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TenantDeletionService tenantDeletionService;

    @Autowired
    private TenantPurgeMonitor tenantPurgeMonitor;

    @Autowired
    private TenantService tenantService;

    private JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @DynamicPropertySource
    static void registerDataSourceProperties(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("spring.datasource.url", postgreSQLContainer::getJdbcUrl);
        dynamicPropertyRegistry.add("spring.datasource.username", postgreSQLContainer::getUsername);
        dynamicPropertyRegistry.add("spring.datasource.password", postgreSQLContainer::getPassword);
    }

    @BeforeEach
    void beforeEach() {
        jdbcTemplate = new JdbcTemplate(
            new DriverManagerDataSource(
                postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(),
                postgreSQLContainer.getPassword()));
    }

    @Test
    void testRequestSignsTheAdministratorOutAndRefusesTheTenant() throws Exception {
        Browser browser = new Browser();

        String email = "request@example.com";

        String tenantId = signUp(browser, email);

        assertThat(browser.get("/api/account")
            .statusCode()).isEqualTo(200);

        HttpResponse<String> wrongPasswordResponse = browser.requestDeletion(email, "Password2");

        assertThat(wrongPasswordResponse.statusCode()).isEqualTo(400);

        HttpResponse<String> wrongConfirmationResponse = browser.requestDeletion("other@example.com", PASSWORD);

        assertThat(wrongConfirmationResponse.statusCode()).isEqualTo(400);
        assertThat(tenantDeletionService.fetchTenantDeletion(tenantId)).isEmpty();

        Browser secondBrowser = new Browser();

        secondBrowser.get("/api/account");

        assertThat(secondBrowser.login(email)
            .statusCode()).isEqualTo(200);

        HttpResponse<String> response = browser.requestDeletion(email, PASSWORD);

        assertThat(response.statusCode()).as(response.body())
            .isEqualTo(200);

        TenantDeletion tenantDeletion = tenantDeletionService.fetchTenantDeletion(tenantId)
            .orElseThrow();

        JsonNode jsonNode = objectMapper.readTree(response.body());

        String purgeAfter = jsonNode.get("purgeAfter")
            .asText();

        assertThat(Instant.parse(purgeAfter)).isCloseTo(tenantDeletion.purgeAfter(), within(1, ChronoUnit.MILLIS))
            .isCloseTo(Instant.now()
                .plus(Duration.ofDays(10)), within(1, ChronoUnit.MINUTES));

        assertThat(browser.get("/api/account")
            .statusCode()).isEqualTo(401);
        assertThat(secondBrowser.get("/api/account")
            .statusCode()).isEqualTo(401);
        assertThat(browser.login(email)
            .statusCode()).isEqualTo(401);
        assertThat(tenantService.getTenantIds()).doesNotContain(tenantId);
    }

    @Test
    void testEmailOfThePendingTenantCannotBeTaken() throws Exception {
        Browser browser = new Browser();
        Browser otherBrowser = new Browser();

        String email = "kept@example.com";
        String otherEmail = "taker@example.com";

        signUp(browser, email);
        signUp(otherBrowser, otherEmail);

        assertThat(browser.requestDeletion(email, PASSWORD)
            .statusCode()).isEqualTo(200);

        for (Map.Entry<String, Integer> entry : Map.of(email, 400, otherEmail, 200)
            .entrySet()) {

            String user = objectMapper.writeValueAsString(
                Map.of("email", entry.getKey(), "langKey", "en", "login", otherEmail));

            assertThat(otherBrowser.post("/api/account", "application/json", user)
                .statusCode()).isEqualTo(entry.getValue());
        }
    }

    @Test
    void testPausedJobCannotBeResumedAfterTheRequest() throws Exception {
        Browser browser = new Browser();

        String email = "paused@example.com";

        String tenantId = signUp(browser, email);
        String activeTenantId = signUp(new Browser(), "active@example.com");

        long jobId = savePausedApprovalJob(tenantId);
        long activeJobId = savePausedApprovalJob(activeTenantId);

        String jobResumeId = getJobResumeId(tenantId, jobId);

        assertThat(browser.requestDeletion(email, PASSWORD)
            .statusCode()).isEqualTo(200);

        Map<String, Object> pausedJob = getJob(tenantId, jobId);

        String signedResumeToken = approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(1));

        ApprovalId approvalId = ApprovalId.of(tenantId, jobId, true);

        String signedApprovalToken = approvalTokens.toSignedToken(approvalId.toString(), Duration.ofHours(1));

        Map<String, Object> decision = Map.of("approved", true, "approvedBy", "reviewer");

        Responder responder = Responder.byteChef("reviewer", "Reviewer");

        assertRefused(() -> jobResumeFacade.resumeJob(signedResumeToken, decision));
        assertRefused(() -> jobResumeFacade.resumeJob(signedResumeToken, decision, responder));
        assertRefused(() -> jobResumeFacade.resumeJobWithReply(signedResumeToken, "yes", responder));
        assertRefused(() -> jobResumeFacade.resumeJobStreaming(signedResumeToken, decision, startedJobId -> {}));
        assertRefused(() -> jobResumeFacade.resumeApproval(signedApprovalToken));
        assertRefused(() -> jobResumeFacade.resumeExpiredJob(jobResumeId));
        assertRefused(() -> TenantContext.runWithTenantId(tenantId, () -> jobResumeFacade.restartJob(jobId, "admin")));

        Browser anonymousBrowser = new Browser();

        assertThat(anonymousBrowser.post(
            "/job/resume/" + signedResumeToken, "application/json", "{\"approved\":true}")
            .statusCode()).isEqualTo(410);
        assertThat(anonymousBrowser.post("/approvals/" + signedApprovalToken, "application/json", "")
            .statusCode()).isEqualTo(410);

        TenantContext.runWithTenantId(
            tenantId, () -> applicationEventPublisher.publishEvent(new ResumeJobEvent(jobId)));

        TenantContext.runWithTenantId(
            tenantId, () -> applicationEventPublisher.publishEvent(ResumeJobEvent.ofStartedJob(jobId)));

        approvalExpiryMonitor.sweepExpiredApprovals();

        assertThat(jobResumeFacade.resumeJob(
            approvalTokens.toSignedToken(getJobResumeId(activeTenantId, activeJobId), Duration.ofHours(1)), decision))
                .isEqualTo(JobResumeOutcome.OK);

        // The events are handled on other threads. Once the job of the active tenant, resumed last, has moved on, the
        // earlier events of the deleted tenant are handled too.
        waitUntilResumeIsHandled(activeTenantId, activeJobId);

        assertThat(getJob(tenantId, jobId)).isEqualTo(pausedJob);
        assertThat(countTaskExecutions(tenantId)).isEqualTo(1);
    }

    @Test
    void testPurgeRemovesTheTenantAndNothingElse() throws Exception {
        Browser browser = new Browser();

        String email = "purged@example.com";

        String tenantId = signUp(browser, email);
        String otherTenantId = signUp(new Browser(), "other-tenant@example.com");

        savePausedApprovalJob(tenantId);

        long otherJobId = savePausedApprovalJob(otherTenantId);

        assertThat(browser.requestDeletion(email, PASSWORD)
            .statusCode()).isEqualTo(200);

        tenantPurgeMonitor.purgeDueTenants();

        assertThat(schemaExists(tenantId)).isTrue();

        jdbcTemplate.update(
            """
                UPDATE public.tenant_deletion
                SET requested_date = requested_date - INTERVAL '11 days', purge_after = purge_after - INTERVAL '11 days'
                WHERE tenant_id = ?
                """,
            tenantId);

        List<String> publicTables = getPublicTables();

        tenantPurgeMonitor.purgeDueTenants();

        TenantDeletion tenantDeletion = tenantDeletionService.fetchTenantDeletion(tenantId)
            .orElseThrow();

        assertThat(tenantDeletion.status()).isEqualTo(TenantDeletion.Status.PURGED);
        assertThat(schemaExists(tenantId)).isFalse();
        assertThat(tenantService.tenantIdsByUserEmailExist(email)).isFalse();
        assertThat(getPublicTables()).isEqualTo(publicTables);
        assertThat(tenantService.getTenantIds()).contains(otherTenantId);
        assertThat(getJob(otherTenantId, otherJobId)).containsEntry("status", Job.Status.WAITING.ordinal());
    }

    private static void assertRefused(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable).satisfies(
            throwable -> assertThat(InactiveTenantException.isCauseOf(throwable)).as(throwable.toString())
                .isTrue());
    }

    private int countTaskExecutions(String tenantId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM " + getSchema(tenantId) + ".task_execution", Integer.class);

        return count == null ? 0 : count;
    }

    private Map<String, Object> getJob(String tenantId, long jobId) {
        return jdbcTemplate.queryForMap(
            "SELECT status, version, metadata::text, end_date, error::text FROM " + getSchema(tenantId) +
                ".job WHERE id = ?",
            jobId);
    }

    private String getJobResumeId(String tenantId, long jobId) {
        return TenantContext.callWithTenantId(tenantId, () -> {
            Job job = jobRepository.findById(jobId)
                .orElseThrow();

            return (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID);
        });
    }

    private List<String> getPublicTables() {
        return jdbcTemplate.queryForList(
            "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY table_name",
            String.class);
    }

    private static String getSchema(String tenantId) {
        return "bytechef_" + tenantId;
    }

    private long savePausedApprovalJob(String tenantId) {
        return TenantContext.callWithTenantId(tenantId, () -> {
            Job job = new Job();

            job.setStatus(Job.Status.WAITING);
            job.setWorkflowId("workflow-1");

            job = jobRepository.save(job);

            long jobId = Objects.requireNonNull(job.getId());

            Instant expiresAt = Instant.now()
                .plus(Duration.ofHours(1));

            TaskExecution taskExecution = taskExecutionService.create(
                TaskExecution.builder()
                    .jobId(jobId)
                    .metadata(Map.of(MetadataConstants.SUSPEND, new Suspend(Map.of(), expiresAt)))
                    .status(TaskExecution.Status.STARTED)
                    .workflowTask(
                        new WorkflowTask(Map.of("name", "approval_1", "type", "approval/v1/requestApproval")))
                    .build());

            JobResumeId jobResumeId = JobResumeId.of(jobId);

            job.setMetadata(
                Map.of(
                    MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, jobResumeId.toString(),
                    MetadataConstants.TASK_EXECUTION_RESUME_ID, taskExecution.getId()));

            jobRepository.save(job);

            return jobId;
        });
    }

    private boolean schemaExists(String tenantId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name = ?", Integer.class,
            getSchema(tenantId));

        return count != null && count > 0;
    }

    private String signUp(Browser browser, String email) throws Exception {
        browser.get("/api/account");

        String user = objectMapper.writeValueAsString(
            Map.of("email", email, "langKey", "en", "login", email, "password", PASSWORD));

        HttpResponse<String> registerResponse = browser.post("/api/register", "application/json", user);

        assertThat(registerResponse.statusCode()).as(registerResponse.body())
            .isEqualTo(201);

        HttpResponse<String> loginResponse = browser.login(email);

        assertThat(loginResponse.statusCode()).as(loginResponse.body())
            .isEqualTo(200);

        List<String> tenantIds = tenantService.getTenantIdsByUserEmail(email);

        return tenantIds.getFirst();
    }

    private void waitUntilResumeIsHandled(String tenantId, long jobId) throws InterruptedException {
        Instant deadline = Instant.now()
            .plus(Duration.ofSeconds(30));

        while (Job.Status.FAILED.ordinal() != (Integer) getJob(tenantId, jobId).get("status")) {
            assertThat(Instant.now()).as("The resumed job of the active tenant is not handled")
                .isBefore(deadline);

            Thread.sleep(100);
        }
    }

    /**
     * Keeps the cookies of one user and sends the CSRF token, as the client does.
     */
    private class Browser {

        private final CookieManager cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        private final HttpClient httpClient = HttpClient.newBuilder()
            .cookieHandler(cookieManager)
            .build();

        private HttpResponse<String> get(String path) throws Exception {
            return send(newRequest(path).GET());
        }

        private HttpResponse<String> login(String email) throws Exception {
            String form = "username=" + URLEncoder.encode(email, StandardCharsets.UTF_8) + "&password=" + PASSWORD +
                "&remember-me=true";

            HttpResponse<String> response = post(
                "/api/authentication", "application/x-www-form-urlencoded", form);

            get("/api/account");

            return response;
        }

        private HttpResponse<String> post(String path, String contentType, String body) throws Exception {
            return send(
                newRequest(path)
                    .header("Content-Type", contentType)
                    .header("X-XSRF-TOKEN", getCsrfToken())
                    .POST(HttpRequest.BodyPublishers.ofString(body)));
        }

        private HttpResponse<String> requestDeletion(String confirmation, String password) throws Exception {
            String body = objectMapper.writeValueAsString(Map.of("confirmation", confirmation, "password", password));

            return post("/api/account/organization/delete", "application/json", body);
        }

        private String getCsrfToken() {
            CookieStore cookieStore = cookieManager.getCookieStore();

            List<HttpCookie> httpCookies = cookieStore.getCookies();

            return httpCookies.stream()
                .filter(httpCookie -> "XSRF-TOKEN".equals(httpCookie.getName()))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElse("none");
        }

        private HttpRequest.Builder newRequest(String path) {
            return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        }

        private HttpResponse<String> send(HttpRequest.Builder httpRequestBuilder) throws Exception {
            return httpClient.send(httpRequestBuilder.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    @TestConfiguration
    static class TenantDeletionIntTestConfiguration {

        @Bean
        @Primary
        JavaMailSender javaMailSender() {
            return mock(JavaMailSender.class);
        }
    }
}
