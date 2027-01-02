/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppIconDTO;
import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunStatus;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.Place;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.PreviewError;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewSelectionDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceStateDTO;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.AppTableExecutionFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowExecutionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.security.AppUserAuthenticator;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.web.rest.config.ByteChefAppCallTestConfiguration;
import com.bytechef.exception.AbstractErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.Group;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.LinkKey;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.domain.TenantKey;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = ByteChefAppCallTestConfiguration.class)
@TestPropertySource(
    properties = {
        "bytechef.app.bytechef-hosting.calls-per-minute=600",
        "bytechef.app.bytechef-hosting.max-request-bytes=1048576", "bytechef.edition=ee",
        "bytechef.security.content-security-policy=default-src 'self'", "bytechef.security.remember-me.key=test",
        "openapi.openAPIDefinition.base-path.automation=/api/automation"
    })
@WebMvcTest(ByteChefAppCallApiController.class)
class ByteChefAppCallApiControllerIntTest {

    private static final long APP_INSTANCE_ID = 11L;
    private static final String APP_PRINCIPAL_PATH = "/api/app/v1/principal";
    private static final String CALLS_PATH = "/api/automation/internal/bytechef-app-instances/{id}/calls";
    private static final String CSRF_TOKEN = "7b0c0f6e-2f0e-4a53-9d7c-1f6f6c9f3c55";
    private static final String DELETE_BODY = "{\"method\":\"delete\",\"key\":\"requests\",\"rowId\":7}";
    private static final String ICON_PATH = "/api/automation/internal/bytechef-app-instances/{id}/icon";
    private static final String LIST_BODY = "{\"method\":\"list\",\"key\":\"requests\"}";
    private static final String MARKER = "leakedMarker";
    private static final int MAX_REQUEST_BYTES = 1048576;
    private static final int MAX_REPORT_BYTES = 65536;
    private static final String OPTIONS_BODY =
        "{\"method\":\"options\",\"key\":\"requests\",\"column\":\"customer\"}";
    private static final String PREVIEW_REPORTS_PATH =
        "/api/automation/internal/bytechef-app-instances/{id}/preview-reports";
    private static final String PREVIEW_SELECTION_PATH =
        "/api/automation/internal/bytechef-app-instances/{id}/preview-selection";
    private static final String PUBLISHED_SOURCE_PATH =
        "/api/automation/internal/bytechef-app-instances/{id}/published-source";
    private static final String REPORT_BODY =
        "{\"sha256\":\"%s\",\"state\":\"RUNNING\",\"errors\":[]}".formatted("a".repeat(64));
    private static final String RUN_WORKFLOW_BODY = "{\"method\":\"runWorkflow\",\"key\":\"approve\"}";
    private static final String SOURCE_PATH = "/api/automation/internal/bytechef-app-instances/{id}/source";
    private static final String SOURCE_STATE_PATH =
        "/api/automation/internal/bytechef-app-instances/{id}/source-state";
    private static final String SESSION_PRINCIPAL_PATH = "/api/automation/internal/principal";
    private static final String SUMMARIZE_BODY = summarizeBody(
        "{\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}]}");

    private final String appKey = String.valueOf(TenantKey.of());

    @MockitoBean
    private ApiKeyService apiKeyService;

    @MockitoBean
    private AppFacade appFacade;

    @MockitoBean
    private AppInstanceService appInstanceService;

    @MockitoBean
    private AppProjectAccess appProjectAccess;

    @Autowired
    private ApplicationProperties applicationProperties;

    @MockitoBean
    private AppService appService;

    @MockitoBean
    private AppUserAuthenticator appUserAuthenticator;

    @MockitoBean
    private AppWorkflowExecutionFacade appWorkflowExecutionFacade;

    @MockitoBean
    private AuthenticationFailureHandler authenticationFailureHandler;

    @MockitoBean
    private AuthenticationSuccessHandler authenticationSuccessHandler;

    @MockitoBean
    private AuthorityService authorityService;

    @MockitoBean
    private ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade;

    @MockitoBean
    private ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade;

    @MockitoBean
    private ByteChefAppPublishFacade byteChefAppPublishFacade;

    @MockitoBean
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

    @MockitoBean
    private AppTableExecutionFacade appTableExecutionFacade;

    @MockitoBean(name = "corsConfigurationSource")
    private CorsConfigurationSource corsConfigurationSource;

    @MockitoBean
    private EnvironmentService environmentService;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private PermissionService permissionService;

    @MockitoBean
    private RememberMeServices rememberMeServices;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private WorkspaceApiKeyService workspaceApiKeyService;

    @BeforeEach
    void beforeEach() {
        AppInstance appInstance = appInstance(APP_INSTANCE_ID, AppHostingTarget.BYTECHEF);
        App app = new App();

        app.setId(1L);
        app.setStatus(AppStatus.ACTIVE);

        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenReturn(true);
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.of(appInstance));
        when(appInstanceService.fetchAppInstanceBySecretKey(appKey)).thenReturn(Optional.of(appInstance));
        when(appService.fetchApp(1L)).thenReturn(Optional.of(app));
        when(userService.isUserActivated(anyString())).thenReturn(true);
        when(userService.fetchCurrentUser()).thenAnswer(
            invocation -> Optional.of(user(SecurityUtils.getCurrentUserLogin())));
        when(appTableExecutionFacade.list(anyString(), isNull(), any()))
            .thenReturn(new AppTablePageDTO(List.of(), 0));
    }

    @Test
    void testRunsAsSignedInUser() throws Exception {
        AtomicReference<AppPrincipal> appPrincipalReference = new AtomicReference<>();
        AtomicReference<String> checkedLoginReference = new AtomicReference<>();

        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenAnswer(invocation -> {
            checkedLoginReference.set(SecurityUtils.getCurrentUserLogin());

            return true;
        });
        when(appWorkflowExecutionFacade.executeWorkflow("approve", Map.of("amount", 12), null))
            .thenAnswer(invocation -> {
                appPrincipalReference.set(AppPrincipal.getCurrent());

                return new AppWorkflowRunDTO(
                    "run-1", "approve", AppWorkflowRunStatus.COMPLETED, Map.of("approved", true), null, null);
            });

        call(
            session("viewer"),
            "{\"method\":\"runWorkflow\",\"key\":\"approve\",\"input\":{\"amount\":12}}")
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(
                    content().json(
                        "{\"runId\":\"run-1\",\"workflowKey\":\"approve\",\"status\":\"COMPLETED\"," +
                            "\"result\":{\"approved\":true},\"errorMessage\":null}",
                        JsonCompareMode.STRICT));

        assertThat(checkedLoginReference).hasValue("viewer");
        assertThat(appPrincipalReference).hasValue(
            new AppPrincipal("public", 1L, APP_INSTANCE_ID, 7L, Environment.PRODUCTION, new AppUser(5L, "viewer")));
    }

    @Test
    void testRunWorkflowWithoutInputSendsAnEmptyOneAndAnswersARunStillGoing() throws Exception {
        when(appWorkflowExecutionFacade.executeWorkflow("approve", Map.of(), null))
            .thenReturn(new AppWorkflowRunDTO("run-1", "approve", AppWorkflowRunStatus.RUNNING, null, null, null));

        call(session("viewer"), RUN_WORKFLOW_BODY)
            .andExpect(status().isOk())
            .andExpect(
                content().json(
                    "{\"runId\":\"run-1\",\"workflowKey\":\"approve\",\"status\":\"RUNNING\"," +
                        "\"result\":null,\"errorMessage\":null}",
                    JsonCompareMode.STRICT));
    }

    @Test
    void testGetRun() throws Exception {
        when(appWorkflowExecutionFacade.getWorkflowRun("run-1")).thenReturn(
            new AppWorkflowRunDTO(
                "run-1", "approve", AppWorkflowRunStatus.FAILED, null, "The workflow failed. Run id: run-1", null));

        call(session("viewer"), "{\"method\":\"getRun\",\"runId\":\"run-1\"}")
            .andExpect(status().isOk())
            .andExpect(
                content().json(
                    "{\"runId\":\"run-1\",\"workflowKey\":\"approve\",\"status\":\"FAILED\"," +
                        "\"result\":null,\"errorMessage\":\"The workflow failed. Run id: run-1\"}",
                    JsonCompareMode.STRICT));
    }

    @Test
    void testList() throws Exception {
        when(appTableExecutionFacade.list(eq("requests"), isNull(), any()))
            .thenReturn(new AppTablePageDTO(List.of(Map.of("id", 7L, "status", "Waiting")), 41));

        call(
            session("viewer"),
            "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[" +
                "{\"column\":\"status\",\"operation\":\"IN\",\"value\":[\"Waiting\",\"Approved\"]}," +
                "{\"column\":\"amount\",\"operation\":\"GREATER\",\"value\":12.5}]," +
                "[{\"column\":\"note\",\"operation\":\"EMPTY\"}]]," +
                "\"sorts\":[{\"column\":\"amount\",\"direction\":\"DESC\"}],\"limit\":20,\"offset\":40}}")
                    .andExpect(status().isOk())
                    .andExpect(
                        content().json(
                            "{\"rows\":[{\"id\":7,\"status\":\"Waiting\"}],\"total\":41}",
                            JsonCompareMode.STRICT));

        assertThat(captureQuery()).isEqualTo(
            new AppTableQueryDTO(
                List.of(
                    List.of(
                        new DataTableRowFilter(
                            "status", DataTableRowFilter.Operation.IN, List.of("Waiting", "Approved")),
                        new DataTableRowFilter("amount", DataTableRowFilter.Operation.GREATER, 12.5)),
                    List.of(new DataTableRowFilter("note", DataTableRowFilter.Operation.EMPTY, null))),
                List.of(new DataTableRowSort("amount", DataTableRowSort.Direction.DESC)), 20, 40));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        LIST_BODY, "{\"method\":\"list\",\"key\":\"requests\",\"query\":{}}"
    })
    void testListWithoutQueryReadsTheFirstFiftyRows(String body) throws Exception {
        call(session("viewer"), body).andExpect(status().isOk());

        assertThat(captureQuery()).isEqualTo(new AppTableQueryDTO(List.of(), List.of(), 50, 0));
    }

    @Test
    void testSummarize() throws Exception {
        Map<String, Object> keys = new LinkedHashMap<>();

        keys.put("created", LocalDate.of(2026, 12, 1));
        keys.put("status", null);

        Map<String, Object> values = new LinkedHashMap<>();

        values.put("rows", 3L);
        values.put("total", new BigDecimal("9007199254740993.000000000"));
        values.put("average", new BigDecimal("10000000.6666667"));
        values.put("firstDay", Date.valueOf("2026-12-02"));
        values.put("lastTime", Timestamp.from(Instant.parse("2026-12-16T23:30:00Z")));

        when(appTableExecutionFacade.summarize(eq("requests"), isNull(), any()))
            .thenReturn(new AppTableSummaryDTO(List.of(new Group(keys, values)), true, "Europe/Zagreb"));

        call(session("viewer"), SUMMARIZE_BODY)
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(
                content().string(
                    "{\"groups\":[{\"keys\":{\"created\":\"2026-12-01\",\"status\":null}," +
                        "\"values\":{\"rows\":3,\"total\":\"9007199254740993\",\"average\":10000000.6666667," +
                        "\"firstDay\":\"2026-12-02\",\"lastTime\":\"2026-12-16T23:30:00Z\"}}]," +
                        "\"isTruncated\":true,\"timeZone\":\"Europe/Zagreb\"}"));

        verify(appTableExecutionFacade).summarize(
            "requests", null,
            new AppTableSummaryQueryDTO(
                List.of(), List.of(), List.of(new Measure("rows", Function.COUNT, null)), List.of(), 100, null));
    }

    @Test
    void testSummarizeByALinkAnswersItsIdAndLabel() throws Exception {
        List<Group> groups = List.of(
            new Group(Map.of("customer", new LinkKey(3, "smith")), Map.of("rows", 2L)),
            new Group(Map.of("customer", new LinkKey(9007199254740993L, "adams")), Map.of("rows", 1L)));

        when(appTableExecutionFacade.summarize(eq("requests"), isNull(), any()))
            .thenReturn(new AppTableSummaryDTO(groups, false, "UTC"));

        call(session("viewer"), SUMMARIZE_BODY)
            .andExpect(status().isOk())
            .andExpect(
                content().json(
                    "{\"groups\":[{\"keys\":{\"customer\":{\"id\":3,\"label\":\"smith\"}},\"values\":{\"rows\":2}}," +
                        "{\"keys\":{\"customer\":{\"id\":\"9007199254740993\",\"label\":\"adams\"}}," +
                        "\"values\":{\"rows\":1}}],\"isTruncated\":false,\"timeZone\":\"UTC\"}",
                    JsonCompareMode.STRICT));
    }

    @Test
    void testOptions() throws Exception {
        Map<String, Object> values = new LinkedHashMap<>();

        values.put("since", Date.valueOf("2026-12-02"));
        values.put("city", null);

        when(appTableExecutionFacade.options("requests", null, "customer", "mit", 20, 40)).thenReturn(
            new AppTableOptionsDTO(List.of(Map.of("id", 3L, "label", "smith", "values", values)), true));

        call(
            session("viewer"),
            "{\"method\":\"options\",\"key\":\"requests\",\"column\":\"customer\",\"search\":\"mit\"," +
                "\"limit\":20,\"offset\":40}")
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(
                        content().json(
                            "{\"options\":[{\"id\":3,\"label\":\"smith\"," +
                                "\"values\":{\"since\":\"2026-12-02\",\"city\":null}}],\"isTruncated\":true}",
                            JsonCompareMode.STRICT));
    }

    @Test
    void testSummarizeOverTheTimeoutIs504() throws Exception {
        when(appTableExecutionFacade.summarize(anyString(), isNull(), any())).thenThrow(
            new ConfigurationException("Told to the viewer", AppErrorType.APP_DATA_TABLE_TIMEOUT));

        call(session("viewer"), SUMMARIZE_BODY)
            .andExpect(status().isGatewayTimeout())
            .andExpect(jsonPath("$.detail").value("Told to the viewer"))
            .andExpect(jsonPath("$.errorCode").value("APP_DATA_TABLE_TIMEOUT"))
            .andExpect(jsonPath("$.errorKey").value(193));
    }

    @Test
    void testSummarizeWithoutAFreePlaceIs429() throws Exception {
        when(appTableExecutionFacade.summarize(anyString(), isNull(), any())).thenThrow(
            new AppCallLimitExceededException("The server is busy, try again later", 2));

        call(session("viewer"), SUMMARIZE_BODY)
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "2"))
            .andExpect(jsonPath("$.detail").value("The server is busy, try again later"))
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_LIMIT_EXCEEDED"));
    }

    @ParameterizedTest
    @MethodSource("summariesAtTheLimits")
    void testSummaryAtItsLimitsIsTaken(String query) throws Exception {
        when(appTableExecutionFacade.summarize(anyString(), isNull(), any()))
            .thenReturn(new AppTableSummaryDTO(List.of(), false, "UTC"));

        call(session("viewer"), summarizeBody(query)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @MethodSource("malformedSummaries")
    void testMalformedSummaryIs400(String query) throws Exception {
        assertMalformed(summarizeBody(query));
    }

    @Test
    void testSummarizeWithoutAQueryIs400() throws Exception {
        assertMalformed("{\"method\":\"summarize\",\"key\":\"requests\"}");
    }

    @Test
    void testInsert() throws Exception {
        Map<String, Object> values = new LinkedHashMap<>();

        values.put("title", "Laptop");
        values.put("amount", 12.5);
        values.put("note", null);

        when(appTableExecutionFacade.insert("requests", null, values))
            .thenReturn(Map.of("id", 8L, "title", "Laptop"));

        call(
            session("viewer"),
            "{\"method\":\"insert\",\"key\":\"requests\"," +
                "\"values\":{\"title\":\"Laptop\",\"amount\":12.5,\"note\":null}}")
                    .andExpect(status().isOk())
                    .andExpect(content().json("{\"id\":8,\"title\":\"Laptop\"}", JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "9007199254740993", "\"9007199254740993\""
    })
    void testUpdateTakesTheRowIdAsANumberOrAsText(String rowId) throws Exception {
        when(appTableExecutionFacade.update("requests", null, 9007199254740993L, Map.of("title", "Phone")))
            .thenReturn(Map.of("id", 9007199254740993L, "title", "Phone"));

        call(
            session("viewer"),
            "{\"method\":\"update\",\"key\":\"requests\",\"rowId\":%s,\"values\":{\"title\":\"Phone\"}}"
                .formatted(rowId))
                    .andExpect(status().isOk())
                    .andExpect(
                        content().json("{\"id\":\"9007199254740993\",\"title\":\"Phone\"}", JsonCompareMode.STRICT));
    }

    @Test
    void testDelete() throws Exception {
        call(session("viewer"), DELETE_BODY)
            .andExpect(status().isOk())
            .andExpect(content().string("{}"));

        verify(appTableExecutionFacade).delete("requests", null, 7L);
    }

    @Test
    void testResultsSendDatesAsIsoTextAndKeepEveryNumber() throws Exception {
        Map<String, Object> row = new LinkedHashMap<>();

        row.put("id", 7L);
        row.put("dueDate", Date.valueOf("2026-12-16"));
        row.put("createdDate", Timestamp.from(Instant.parse("2026-12-16T23:30:00.123456Z")));
        row.put("note", null);
        row.put("whole", new BigDecimal("1200.000000000"));
        row.put("fraction", new BigDecimal("0.100000000"));
        row.put("largestSafeWhole", 9007199254740991L);
        row.put("smallestSafeWhole", -9007199254740991L);
        row.put("firstUnsafeWhole", 9007199254740992L);
        row.put("roundUnsafeWhole", new BigDecimal("1E+16"));
        row.put("tooLongWhole", 9007199254740993L);
        row.put("largestLong", Long.MAX_VALUE);
        row.put("tooLongDecimal", new BigDecimal("12345678901234567890123456789.123456789"));
        row.put("tooManyDigits", new BigDecimal("1234567890.123456789"));
        row.put("negative", new BigDecimal("-12345678901234567890.5"));

        when(appTableExecutionFacade.list(eq("requests"), isNull(), any()))
            .thenReturn(new AppTablePageDTO(List.of(row), 1));

        call(session("viewer"), LIST_BODY)
            .andExpect(status().isOk())
            .andExpect(
                content().string(
                    "{\"rows\":[{\"id\":7,\"dueDate\":\"2026-12-16\"," +
                        "\"createdDate\":\"2026-12-16T23:30:00.123456Z\",\"note\":null,\"whole\":1200," +
                        "\"fraction\":0.1,\"largestSafeWhole\":9007199254740991," +
                        "\"smallestSafeWhole\":-9007199254740991," +
                        "\"firstUnsafeWhole\":\"9007199254740992\"," +
                        "\"roundUnsafeWhole\":\"10000000000000000\"," +
                        "\"tooLongWhole\":\"9007199254740993\",\"largestLong\":\"9223372036854775807\"," +
                        "\"tooLongDecimal\":\"12345678901234567890123456789.123456789\"," +
                        "\"tooManyDigits\":\"1234567890.123456789\"," +
                        "\"negative\":\"-12345678901234567890.5\"}],\"total\":1}"));
    }

    @Test
    void testLinkedRowsKeepTheirFormAndTheirNumbers() throws Exception {
        Map<String, Object> linkedValues = new LinkedHashMap<>();

        linkedValues.put("name", "Ana");
        linkedValues.put("since", Date.valueOf("2026-12-16"));
        linkedValues.put("credit", new BigDecimal("12345678901234567890.500000000"));
        linkedValues.put("city", null);

        Map<String, Object> linkedRow = new LinkedHashMap<>();

        linkedRow.put("id", 9007199254740993L);
        linkedRow.put("label", "Ana");
        linkedRow.put("values", linkedValues);

        Map<String, Object> row = new LinkedHashMap<>();

        row.put("id", 7L);
        row.put("customer", linkedRow);
        row.put("agent", null);

        String expectedRow = "{\"id\":7,\"customer\":{\"id\":\"9007199254740993\",\"label\":\"Ana\"," +
            "\"values\":{\"name\":\"Ana\",\"since\":\"2026-12-16\",\"credit\":\"12345678901234567890.5\"," +
            "\"city\":null}},\"agent\":null}";

        when(appTableExecutionFacade.list(eq("requests"), isNull(), any()))
            .thenReturn(new AppTablePageDTO(List.of(row), 1));
        when(appTableExecutionFacade.insert(eq("requests"), isNull(), any())).thenReturn(row);
        when(appTableExecutionFacade.update(eq("requests"), isNull(), anyLong(), any())).thenReturn(row);

        call(session("viewer"), LIST_BODY)
            .andExpect(status().isOk())
            .andExpect(content().string("{\"rows\":[" + expectedRow + "],\"total\":1}"));
        call(session("viewer"), "{\"method\":\"insert\",\"key\":\"requests\",\"values\":{\"customer\":1}}")
            .andExpect(status().isOk())
            .andExpect(content().string(expectedRow));
        call(
            session("viewer"),
            "{\"method\":\"update\",\"key\":\"requests\",\"rowId\":7,\"values\":{\"customer\":\"1\"}}")
                .andExpect(status().isOk())
                .andExpect(content().string(expectedRow));
    }

    @Test
    void testAWholeRowOfTheRowServiceNeverLeavesTheServer() throws Exception {
        DataTableRow dataTableRow = new DataTableRow(9L, "secret-external-id", Map.of("salary", "secret-salary"));

        when(appTableExecutionFacade.list(eq("requests"), isNull(), any()))
            .thenReturn(new AppTablePageDTO(List.of(Map.of("id", 7L, "customer", dataTableRow)), 1));

        call(session("viewer"), LIST_BODY)
            .andExpect(status().isInternalServerError())
            .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void testWorkflowResultsKeepEveryNumberAtAnyDepth() throws Exception {
        BigInteger largeNumber = new BigInteger("123456789012345678901234567890");

        when(appWorkflowExecutionFacade.getWorkflowRun("run-1")).thenReturn(
            new AppWorkflowRunDTO(
                "run-1", "approve", AppWorkflowRunStatus.COMPLETED,
                Map.of("orders", Arrays.asList(Map.of("id", largeNumber), 1.5, null, "text", true)), null, null));

        call(session("viewer"), "{\"method\":\"getRun\",\"runId\":\"run-1\"}")
            .andExpect(status().isOk())
            .andExpect(
                content().string(
                    containsString(
                        "\"result\":{\"orders\":[{\"id\":\"123456789012345678901234567890\"},1.5,null," +
                            "\"text\",true]}")));
    }

    @Test
    void testRequiresAppUse() throws Exception {
        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenReturn(false);

        call(session("viewer"), "not json")
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        verifyNoInteractions(appWorkflowExecutionFacade, appTableExecutionFacade);
    }

    @Test
    void testUnknownInstanceAndOneHostedElsewhereAnswerLikeAMissingScope() throws Exception {
        when(permissionService.hasResourceScope(anyLong(), anyString(), anyString())).thenReturn(false);

        String missingScopeBody = getForbiddenBody("12");

        when(permissionService.hasResourceScope(anyLong(), anyString(), anyString())).thenReturn(true);
        when(appInstanceService.fetchAppInstance(12L)).thenReturn(Optional.empty());

        assertThat(getForbiddenBody("12")).isEqualTo(missingScopeBody);

        when(appInstanceService.fetchAppInstance(12L))
            .thenReturn(Optional.of(appInstance(12L, AppHostingTarget.VERCEL)));

        assertThat(getForbiddenBody("12")).isEqualTo(missingScopeBody);
        assertThat(getForbiddenBody("99999999999999999999")).isEqualTo(
            missingScopeBody.replace("/12/", "/99999999999999999999/"));
        assertThat(getForbiddenBody("abc")).isEqualTo(missingScopeBody.replace("/12/", "/abc/"));

        verifyNoInteractions(appWorkflowExecutionFacade, appTableExecutionFacade);
    }

    @Test
    void testDevelopmentInstanceWithAppUseOnlyAnswersLikeAMissingScope() throws Exception {
        when(permissionService.hasResourceScope(12L, "AppInstance", "APP_USE")).thenReturn(false);

        String missingScopeBody = getForbiddenBody("12");

        AppInstance developmentAppInstance = appInstance(12L, AppHostingTarget.BYTECHEF);

        developmentAppInstance.setEnvironment(Environment.DEVELOPMENT);

        when(permissionService.hasResourceScope(12L, "AppInstance", "APP_USE")).thenReturn(true);
        when(appInstanceService.fetchAppInstance(12L)).thenReturn(Optional.of(developmentAppInstance));

        assertThat(getForbiddenBody("12")).isEqualTo(missingScopeBody);

        verifyNoInteractions(appWorkflowExecutionFacade, appTableExecutionFacade);
    }

    @Test
    void testDevelopmentInstanceTakesCallsWithAppManage() throws Exception {
        AppInstance developmentAppInstance = appInstance(APP_INSTANCE_ID, AppHostingTarget.BYTECHEF);

        developmentAppInstance.setEnvironment(Environment.DEVELOPMENT);

        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.of(developmentAppInstance));
        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_MANAGE")).thenReturn(true);

        call(session("viewer"), LIST_BODY).andExpect(status().isOk());

        verify(appTableExecutionFacade).list(eq("requests"), isNull(), any());
    }

    @Test
    void testProductionInstanceTakesCallsWithAppUseOnly() throws Exception {
        call(session("viewer"), LIST_BODY).andExpect(status().isOk());

        verify(appTableExecutionFacade).list(eq("requests"), isNull(), any());
        verify(permissionService, never()).hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_MANAGE");
    }

    @Test
    void testRefusesCsrfMissing() throws Exception {
        MockHttpServletRequestBuilder requestBuilder = post(CALLS_PATH, APP_INSTANCE_ID)
            .session(session("viewer"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(LIST_BODY);

        mockMvc.perform(requestBuilder)
            .andExpect(status().isForbidden());

        mockMvc.perform(requestBuilder.cookie(new Cookie("XSRF-TOKEN", CSRF_TOKEN)))
            .andExpect(status().isForbidden());

        verifyNoInteractions(permissionService, appTableExecutionFacade);
    }

    @Test
    void testRequiresASession() throws Exception {
        mockMvc.perform(callRequest(LIST_BODY))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(permissionService, appTableExecutionFacade);
    }

    @Test
    void testRefusesAppKeyHeader() throws Exception {
        mockMvc.perform(post(APP_PRINCIPAL_PATH).header("Authorization", "Bearer " + appKey))
            .andExpect(status().isOk())
            .andExpect(content().string("AppPrincipal"));

        mockMvc.perform(callRequest(LIST_BODY).header("Authorization", "Bearer " + appKey))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(callRequest(LIST_BODY).header("X-App-Key", appKey))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(permissionService, appTableExecutionFacade);
    }

    @Test
    void testSessionRefusedOnPublicAppApi() throws Exception {
        MockHttpSession session = session("viewer");

        mockMvc.perform(get(SESSION_PRINCIPAL_PATH).session(session))
            .andExpect(status().isOk())
            .andExpect(content().string("User"));

        mockMvc.perform(withCsrf(post(APP_PRINCIPAL_PATH).session(session)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void testUnknownMethodIs400() throws Exception {
        assertMalformed("{\"method\":\"%s\",\"key\":\"requests\"}".formatted(MARKER));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "null", "leakedMarker", "\"leakedMarker\"", "[{\"method\":\"list\",\"key\":\"leakedMarker\"}]",
        "{\"method\":\"list\",\"key\":\"leakedMarker\"", "{\"method\":\"list\",\"key\":\"leakedMarker\"} {}",
        "{\"method\":\"list\",\"key\":\"requests\",\"key\":\"leakedMarker\"}",
        "{\"key\":\"leakedMarker\"}", "{\"method\":1,\"key\":\"leakedMarker\"}",
        "{\"method\":\"LIST\",\"key\":\"leakedMarker\"}",
        "{\"method\":\"list\",\"key\":\"requests\",\"leakedMarker\":1}",
        "{\"method\":\"list\",\"key\":\"requests\",\"values\":{\"leakedMarker\":1}}",
        "{\"method\":\"runWorkflow\"}", "{\"method\":\"runWorkflow\",\"key\":null}",
        "{\"method\":\"runWorkflow\",\"key\":5}", "{\"method\":\"runWorkflow\",\"key\":\"a\\u0000leakedMarker\"}",
        "{\"method\":\"runWorkflow\",\"key\":\"approve\",\"input\":[\"leakedMarker\"]}",
        "{\"method\":\"runWorkflow\",\"key\":\"approve\",\"input\":null}",
        "{\"method\":\"runWorkflow\",\"key\":\"approve\",\"runId\":\"leakedMarker\"}",
        "{\"method\":\"runWorkflow\",\"key\":\"approve\",\"waitSeconds\":60}",
        "{\"method\":\"getRun\"}", "{\"method\":\"getRun\",\"runId\":1}",
        "{\"method\":\"getRun\",\"runId\":\"leakedMarker\\u0000\"}",
        "{\"method\":\"getRun\",\"runId\":\"run-1\",\"key\":\"leakedMarker\"}",
        "{\"method\":\"insert\",\"key\":\"requests\"}",
        "{\"method\":\"insert\",\"key\":\"requests\",\"values\":\"leakedMarker\"}",
        "{\"method\":\"insert\",\"key\":\"requests\",\"values\":{},\"rowId\":1}",
        "{\"method\":\"update\",\"key\":\"requests\",\"values\":{}}",
        "{\"method\":\"update\",\"key\":\"requests\",\"rowId\":1}",
        "{\"method\":\"delete\",\"key\":\"requests\"}",
        "{\"method\":\"delete\",\"key\":\"requests\",\"rowId\":null}",
        "{\"method\":\"delete\",\"key\":\"requests\",\"rowId\":1.5}",
        "{\"method\":\"delete\",\"key\":\"requests\",\"rowId\":true}",
        "{\"method\":\"delete\",\"key\":\"requests\",\"rowId\":\"leakedMarker\"}",
        "{\"method\":\"delete\",\"key\":\"requests\",\"rowId\":\"\"}",
        "{\"method\":\"delete\",\"key\":\"requests\",\"rowId\":9223372036854775808}",
        "{\"method\":\"delete\",\"key\":\"requests\",\"rowId\":\"9223372036854775808\"}",
        "{\"method\":\"options\",\"key\":\"requests\"}",
        "{\"method\":\"options\",\"column\":\"customer\"}",
        "{\"method\":\"options\",\"key\":\"requests\",\"column\":\" \"}",
        "{\"method\":\"options\",\"key\":\"requests\",\"column\":{\"leakedMarker\":1}}",
        "{\"method\":\"options\",\"key\":\"requests\",\"column\":\"customer\",\"search\":1}",
        "{\"method\":\"options\",\"key\":\"requests\",\"column\":\"customer\",\"search\":[\"leakedMarker\"]}",
        "{\"method\":\"options\",\"key\":\"requests\",\"column\":\"customer\",\"limit\":\"leakedMarker\"}",
        "{\"method\":\"options\",\"key\":\"requests\",\"column\":\"customer\",\"offset\":1.5}",
        "{\"method\":\"options\",\"key\":\"requests\",\"column\":\"customer\",\"labelColumn\":\"leakedMarker\"}",
        "{\"method\":\"options\",\"key\":\"requests\",\"column\":\"customer\",\"query\":{}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":[]}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"leakedMarker\":1}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"limit\":\"leakedMarker\"}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"limit\":1.5}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"offset\":2147483648}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":{}}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[{\"column\":\"leakedMarker\"}]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[\"leakedMarker\"]]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[{\"operation\":\"EMPTY\"}]]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[{\"column\":\"leakedMarker\"}]]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[{\"column\":\"status\"," +
            "\"operation\":\"leakedMarker\",\"value\":1}]]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[{\"column\":\"leakedMarker\"," +
            "\"operation\":\"EQUALS\"}]]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[{\"column\":\"status\"," +
            "\"operation\":\"EQUALS\",\"value\":1,\"leakedMarker\":1}]]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"sorts\":[{\"column\":\"leakedMarker\"}]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"sorts\":[{\"column\":\" \"," +
            "\"direction\":\"ASC\"}]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"sorts\":[{\"column\":\"status\"," +
            "\"direction\":\"leakedMarker\"}]}}"
    })
    void testMalformedBodyIs400(String body) throws Exception {
        assertMalformed(body);
    }

    @Test
    void testDeeplyNestedBodyIs400() throws Exception {
        assertMalformed(
            "{\"method\":\"runWorkflow\",\"key\":\"approve\",\"input\":{\"a\":" + "[".repeat(5000) +
                "]".repeat(5000) + "}}");
    }

    @Test
    void testBodyOverTheLimitIs413() throws Exception {
        String largestBody = LIST_BODY + " ".repeat(MAX_REQUEST_BYTES - LIST_BODY.length());

        MvcResult mvcResult = mockMvc.perform(
            callRequest(largestBody + " ")
                .header("Content-Length", "10")
                .session(session("viewer")))
            .andExpect(status().isContentTooLarge())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_TOO_LARGE"))
            .andExpect(jsonPath("$.errorKey").value(169))
            .andReturn();

        assertNothingInternal(mvcResult);
        verifyNoInteractions(appWorkflowExecutionFacade, appTableExecutionFacade);

        call(session("viewer"), largestBody).andExpect(status().isOk());
    }

    @ParameterizedTest
    @MethodSource("queriesAtTheLimits")
    void testQueryAtItsLimitsIsTaken(String query) throws Exception {
        call(session("viewer"), listBody(query)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @MethodSource("queriesOverTheLimits")
    void testQueryOverItsLimitsIs400(String query) throws Exception {
        assertMalformed(listBody(query));
    }

    @Test
    void testOtherContentTypeIsRefused() throws Exception {
        MockHttpServletRequestBuilder requestBuilder = withCsrf(
            post(CALLS_PATH, APP_INSTANCE_ID)
                .session(session("viewer"))
                .contentType(MediaType.TEXT_PLAIN)
                .content(LIST_BODY));

        mockMvc.perform(requestBuilder)
            .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(appTableExecutionFacade);
    }

    @Test
    void testRateLimit() throws Exception {
        long appInstanceId = 21L;
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        int callsPerMinute = bytechefHosting.getCallsPerMinute();

        when(permissionService.hasResourceScope(appInstanceId, "AppInstance", "APP_USE")).thenReturn(true);
        when(appInstanceService.fetchAppInstance(appInstanceId))
            .thenReturn(Optional.of(appInstance(appInstanceId, AppHostingTarget.BYTECHEF)));
        when(appTableExecutionFacade.list(anyString(), isNull(), any())).thenThrow(new IllegalStateException());

        bytechefHosting.setCallsPerMinute(2);

        try {
            call(appInstanceId, session("viewer"), "not json").andExpect(status().isBadRequest());
            call(appInstanceId, session("viewer"), LIST_BODY).andExpect(status().isInternalServerError());

            for (String body : List.of("not json", LIST_BODY, OPTIONS_BODY)) {
                MvcResult mvcResult = call(appInstanceId, session("viewer"), body)
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.errorCode").value("APP_CALL_LIMIT_EXCEEDED"))
                    .andExpect(jsonPath("$.errorKey").value(168))
                    .andReturn();

                MockHttpServletResponse response = mvcResult.getResponse();

                assertThat(Integer.parseInt(Objects.requireNonNull(response.getHeader("Retry-After"))))
                    .isBetween(1, 60);
            }

            call(appInstanceId, session("colleague"), LIST_BODY).andExpect(status().isInternalServerError());
        } finally {
            bytechefHosting.setCallsPerMinute(callsPerMinute);
        }
    }

    @Test
    void testPathTraversalKeyIs404() throws Exception {
        when(appWorkflowExecutionFacade.executeWorkflow("../../graphql", Map.of(), null)).thenThrow(
            new ConfigurationException("Workflow not found", AppErrorType.APP_WORKFLOW_NOT_FOUND));

        call(session("viewer"), "{\"method\":\"runWorkflow\",\"key\":\"../../graphql\"}")
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("APP_WORKFLOW_NOT_FOUND"));

        verify(appWorkflowExecutionFacade).executeWorkflow("../../graphql", Map.of(), null);
    }

    @Test
    void testSuspendedInstanceIs409() throws Exception {
        when(appWorkflowExecutionFacade.executeWorkflow("approve", Map.of(), null)).thenThrow(
            new ConfigurationException("The app is suspended", AppErrorType.APP_DISABLED));

        call(session("viewer"), RUN_WORKFLOW_BODY)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("APP_DISABLED"));
    }

    @ParameterizedTest
    @MethodSource("appErrors")
    void testAppErrorsAnswerTheirStatusAndName(AppErrorType errorType, int expectedStatus) throws Exception {
        when(appTableExecutionFacade.list(anyString(), isNull(), any())).thenThrow(
            new ConfigurationException("Told to the viewer", new SQLException("SELECT secret"), errorType));

        MvcResult mvcResult = call(session("viewer"), LIST_BODY)
            .andExpect(status().is(expectedStatus))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(expectedStatus))
            .andExpect(jsonPath("$.detail").value("Told to the viewer"))
            .andExpect(jsonPath("$.errorCode").value(AppErrorType.nameOf(errorType.getErrorKey())))
            .andExpect(jsonPath("$.errorKey").value(errorType.getErrorKey()))
            .andReturn();

        assertNothingInternal(mvcResult);
    }

    @ParameterizedTest
    @MethodSource("unexpectedExceptions")
    void testUnexpectedExceptionIs500WithAGeneralMessage(Exception exception) throws Exception {
        doThrow(exception).when(appTableExecutionFacade)
            .delete(anyString(), isNull(), anyLong());

        MvcResult mvcResult = call(session("viewer"), DELETE_BODY)
            .andExpect(status().isInternalServerError())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("The call failed"))
            .andReturn();

        assertNothingInternal(mvcResult);
    }

    @Test
    void testParallelRequestsOfOneSessionDoNotSeeEachOthersPrincipal() throws Exception {
        MockHttpSession session = session("viewer");
        CountDownLatch enteredCountDownLatch = new CountDownLatch(1);
        CountDownLatch releaseCountDownLatch = new CountDownLatch(1);
        AtomicReference<AppPrincipal> appPrincipalReference = new AtomicReference<>();

        doAnswer(invocation -> {
            enteredCountDownLatch.countDown();

            assertThat(releaseCountDownLatch.await(30, TimeUnit.SECONDS)).isTrue();

            appPrincipalReference.set(AppPrincipal.getCurrent());

            return null;
        }).when(appTableExecutionFacade)
            .delete(anyString(), isNull(), anyLong());

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<ResultActions> future = executorService.submit(() -> call(session, DELETE_BODY));

            try {
                assertThat(enteredCountDownLatch.await(30, TimeUnit.SECONDS)).isTrue();

                assertSessionIsTheUsers(session);
            } finally {
                releaseCountDownLatch.countDown();
            }

            ResultActions resultActions = future.get(30, TimeUnit.SECONDS);

            resultActions.andExpect(status().isOk());
        }

        assertThat(appPrincipalReference).hasValue(
            new AppPrincipal("public", 1L, APP_INSTANCE_ID, 7L, Environment.PRODUCTION, new AppUser(5L, "viewer")));
        assertSessionIsTheUsers(session);
    }

    @Test
    void testParallelCallsOfOneSessionToTwoInstancesKeepTheirOwnPrincipal() throws Exception {
        long otherAppInstanceId = 12L;
        MockHttpSession session = session("viewer");
        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);

        when(permissionService.hasResourceScope(otherAppInstanceId, "AppInstance", "APP_USE")).thenReturn(true);
        when(appInstanceService.fetchAppInstance(otherAppInstanceId))
            .thenReturn(Optional.of(appInstance(otherAppInstanceId, AppHostingTarget.BYTECHEF)));
        when(appTableExecutionFacade.list(anyString(), isNull(), any())).thenAnswer(invocation -> {
            cyclicBarrier.await(30, TimeUnit.SECONDS);

            AppPrincipal appPrincipal = AppPrincipal.getCurrent();

            cyclicBarrier.await(30, TimeUnit.SECONDS);

            return new AppTablePageDTO(List.of(), appPrincipal.appInstanceId());
        });

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            List<Future<ResultActions>> futures = new ArrayList<>();

            for (long appInstanceId : List.of(APP_INSTANCE_ID, otherAppInstanceId)) {
                futures.add(executorService.submit(() -> call(appInstanceId, session, LIST_BODY)));
            }

            Future<ResultActions> future = futures.getFirst();
            Future<ResultActions> otherFuture = futures.getLast();

            ResultActions resultActions = future.get(60, TimeUnit.SECONDS);
            ResultActions otherResultActions = otherFuture.get(60, TimeUnit.SECONDS);

            resultActions.andExpect(jsonPath("$.total").value(APP_INSTANCE_ID));
            otherResultActions.andExpect(jsonPath("$.total").value(otherAppInstanceId));
        }
    }

    @Test
    void testSessionStillWorksAfterAFailedCall() throws Exception {
        MockHttpSession session = session("viewer");

        when(appTableExecutionFacade.list(anyString(), isNull(), any())).thenThrow(new IllegalStateException());

        call(session, LIST_BODY).andExpect(status().isInternalServerError());

        assertSessionIsTheUsers(session);

        call(session, DELETE_BODY).andExpect(status().isOk());
    }

    @Test
    void testPublishedSource() throws Exception {
        AtomicReference<String> loginReference = new AtomicReference<>();

        when(byteChefAppPublishFacade.getPublishedSource(APP_INSTANCE_ID)).thenAnswer(invocation -> {
            loginReference.set(SecurityUtils.getCurrentUserLogin());

            return new ByteChefAppSourceDTO(
                "<script>alert(1)</script>", "hash", "Purchase requests", Environment.PRODUCTION, "Marko Horvat",
                "https://bytechef.example.com", 10485760, true);
        });

        mockMvc.perform(
            get(PUBLISHED_SOURCE_PATH, APP_INSTANCE_ID)
                .session(session("viewer"))
                .accept(MediaType.TEXT_HTML, MediaType.ALL))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(
                content().json(
                    "{\"source\":\"<script>alert(1)</script>\",\"sha256\":\"hash\",\"appName\":\"Purchase requests\","
                        + "\"environment\":\"PRODUCTION\",\"ownerName\":\"Marko Horvat\","
                        + "\"publicUrl\":\"https://bytechef.example.com\",\"maxFileSizeBytes\":10485760,"
                        + "\"hasIcon\":true}",
                    JsonCompareMode.STRICT));

        assertThat(loginReference).hasValue("viewer");

        verifyNoInteractions(byteChefAppSourceFacade);
    }

    @Test
    void testPublishedSourceRefusalsAnswerTheSameBodyAsTheCallEndpoint() throws Exception {
        when(byteChefAppPublishFacade.getPublishedSource(anyLong())).thenThrow(
            new AccessDeniedException("Access Denied"));

        for (Object appInstanceId : List.of(APP_INSTANCE_ID, 99L, "abc")) {
            mockMvc.perform(get(PUBLISHED_SOURCE_PATH, appInstanceId).session(session("viewer")))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.detail").value("Access denied"));
        }
    }

    @ParameterizedTest
    @MethodSource("publishedSourceErrors")
    void testPublishedSourceErrors(AppErrorType appErrorType, int status) throws Exception {
        when(byteChefAppPublishFacade.getPublishedSource(APP_INSTANCE_ID)).thenThrow(
            new ConfigurationException("The source is refused", appErrorType));

        mockMvc.perform(get(PUBLISHED_SOURCE_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().is(status))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value(AppErrorType.nameOf(appErrorType.getErrorKey())));
    }

    @Test
    void testPublishedSourceFailureTellsNothingInternal() throws Exception {
        when(byteChefAppPublishFacade.getPublishedSource(APP_INSTANCE_ID)).thenThrow(
            new IllegalStateException("secret"));

        MvcResult mvcResult = mockMvc.perform(
            get(PUBLISHED_SOURCE_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isInternalServerError())
            .andReturn();

        assertNothingInternal(mvcResult);
    }

    @Test
    void testPublishedSourceWithoutASessionIsRefused() throws Exception {
        mockMvc.perform(get(PUBLISHED_SOURCE_PATH, APP_INSTANCE_ID))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get(PUBLISHED_SOURCE_PATH, APP_INSTANCE_ID).header("X-App-Key", appKey))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(byteChefAppPublishFacade);
    }

    @Test
    void testSource() throws Exception {
        AtomicReference<String> loginReference = new AtomicReference<>();

        when(byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID)).thenAnswer(invocation -> {
            loginReference.set(SecurityUtils.getCurrentUserLogin());

            return new ByteChefAppSourceDTO(
                "<script>alert(1)</script>", "hash", "Purchase requests", Environment.PRODUCTION, "Marko Horvat",
                "https://bytechef.example.com", 10485760, true);
        });

        mockMvc.perform(
            get(SOURCE_PATH, APP_INSTANCE_ID)
                .session(session("viewer"))
                .accept(MediaType.TEXT_HTML, MediaType.ALL))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(
                content().json(
                    "{\"source\":\"<script>alert(1)</script>\",\"sha256\":\"hash\",\"appName\":\"Purchase requests\","
                        + "\"environment\":\"PRODUCTION\",\"ownerName\":\"Marko Horvat\","
                        + "\"publicUrl\":\"https://bytechef.example.com\",\"maxFileSizeBytes\":10485760,"
                        + "\"hasIcon\":true}",
                    JsonCompareMode.STRICT));

        assertThat(loginReference).hasValue("viewer");
    }

    @Test
    void testSourceRefusalsAnswerTheSameBodyAsTheCallEndpoint() throws Exception {
        when(byteChefAppSourceFacade.getRunnableDraft(anyLong())).thenThrow(
            new AccessDeniedException("Access Denied"));

        for (Object appInstanceId : List.of(APP_INSTANCE_ID, 99L, "abc")) {
            mockMvc.perform(get(SOURCE_PATH, appInstanceId).session(session("viewer")))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.detail").value("Access denied"));
        }
    }

    @ParameterizedTest
    @MethodSource("sourceErrors")
    void testSourceErrors(AppErrorType appErrorType, int status) throws Exception {
        when(byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID)).thenThrow(
            new ConfigurationException("The source is refused", appErrorType));

        mockMvc.perform(get(SOURCE_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().is(status))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value(AppErrorType.nameOf(appErrorType.getErrorKey())));
    }

    @Test
    void testSourceFailureTellsNothingInternal() throws Exception {
        when(byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID)).thenThrow(
            new IllegalStateException("secret"));

        MvcResult mvcResult = mockMvc.perform(get(SOURCE_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isInternalServerError())
            .andReturn();

        assertNothingInternal(mvcResult);
    }

    @Test
    void testSourceWithoutASessionIsRefused() throws Exception {
        mockMvc.perform(get(SOURCE_PATH, APP_INSTANCE_ID))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get(SOURCE_PATH, APP_INSTANCE_ID).header("X-App-Key", appKey))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(byteChefAppSourceFacade);
    }

    @Test
    void testSourceState() throws Exception {
        when(byteChefAppSourceFacade.getSourceState(APP_INSTANCE_ID)).thenReturn(
            new ByteChefAppSourceStateDTO("hash"));

        mockMvc.perform(get(SOURCE_STATE_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().json("{\"sha256\":\"hash\"}", JsonCompareMode.STRICT));
    }

    @Test
    void testSourceStateIsRefused() throws Exception {
        mockMvc.perform(get(SOURCE_STATE_PATH, APP_INSTANCE_ID))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(byteChefAppSourceFacade);

        when(byteChefAppSourceFacade.getSourceState(anyLong())).thenThrow(new AccessDeniedException("Access Denied"));

        mockMvc.perform(get(SOURCE_STATE_PATH, 99L).session(session("viewer")))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "image/jpeg", "image/png", "image/webp"
    })
    void testIcon(String contentType) throws Exception {
        AtomicReference<String> loginReference = new AtomicReference<>();
        byte[] content = {
            1, 2, 3
        };

        when(appFacade.getAppInstanceIcon(APP_INSTANCE_ID)).thenAnswer(invocation -> {
            loginReference.set(SecurityUtils.getCurrentUserLogin());

            return Optional.of(new AppIconDTO(content, contentType));
        });

        mockMvc.perform(
            get(ICON_PATH, APP_INSTANCE_ID)
                .session(session("viewer"))
                .accept(MediaType.TEXT_HTML))
            .andExpect(status().isOk())
            .andExpect(header().stringValues("Cache-Control", "no-store"))
            .andExpect(header().stringValues("Content-Type", contentType))
            .andExpect(header().stringValues("Cross-Origin-Resource-Policy", "same-origin"))
            .andExpect(header().stringValues("X-Content-Type-Options", "nosniff"))
            .andExpect(content().bytes(content));

        assertThat(loginReference).hasValue("viewer");

        verifyNoInteractions(appInstanceService, appService, permissionService);
    }

    @Test
    void testIconOfAnAppWithoutIconAnswersNotFound() throws Exception {
        when(appFacade.getAppInstanceIcon(APP_INSTANCE_ID)).thenReturn(Optional.empty());

        mockMvc.perform(get(ICON_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isNotFound())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().string(""));
    }

    @Test
    void testIconRefusalsAnswerTheSameBodyAsTheCallEndpoint() throws Exception {
        when(appFacade.getAppInstanceIcon(APP_INSTANCE_ID)).thenThrow(new AccessDeniedException("Access Denied"));
        when(appFacade.getAppInstanceIcon(99L)).thenThrow(new AccessDeniedException("Access denied"));

        List<String> bodies = new ArrayList<>();

        for (Object appInstanceId : List.of(APP_INSTANCE_ID, 99L, "abc")) {
            MvcResult mvcResult = mockMvc.perform(
                get(ICON_PATH, appInstanceId)
                    .session(session("viewer"))
                    .accept("image/avif", "image/webp", "image/png"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.detail").value("Access denied"))
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            String body = response.getContentAsString();

            bodies.add(body.replace("/" + appInstanceId + "/", "/id/"));
        }

        assertThat(bodies).containsOnly(bodies.getFirst());
    }

    @ParameterizedTest
    @MethodSource("iconErrors")
    void testIconErrors(AppErrorType appErrorType, int status) throws Exception {
        when(appFacade.getAppInstanceIcon(APP_INSTANCE_ID)).thenThrow(
            new ConfigurationException("The icon is refused", appErrorType));

        mockMvc.perform(get(ICON_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().is(status))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value(AppErrorType.nameOf(appErrorType.getErrorKey())));
    }

    @Test
    void testIconFailureTellsNothingInternal() throws Exception {
        when(appFacade.getAppInstanceIcon(APP_INSTANCE_ID)).thenThrow(new IllegalStateException("secret"));

        MvcResult mvcResult = mockMvc.perform(get(ICON_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isInternalServerError())
            .andReturn();

        assertNothingInternal(mvcResult);
    }

    @Test
    void testIconWithoutASessionIsRefused() throws Exception {
        mockMvc.perform(get(ICON_PATH, APP_INSTANCE_ID))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get(ICON_PATH, APP_INSTANCE_ID).header("X-App-Key", appKey))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(appFacade);
    }

    @Test
    void testReportIsPassedOnWithoutCountingAsACall() throws Exception {
        AtomicReference<String> loginReference = new AtomicReference<>();

        doAnswer(invocation -> {
            loginReference.set(SecurityUtils.getCurrentUserLogin());

            return null;
        }).when(byteChefAppPreviewReportFacade)
            .report(anyLong(), any());

        report(
            APP_INSTANCE_ID,
            "{\"sha256\":\"abc\",\"state\":\"FAILED\",\"errors\":[" +
                "{\"place\":\"COMPILE\",\"line\":4,\"column\":23,\"detail\":\"Expected <b>\\n\"}," +
                "{\"place\":\"CALL\",\"code\":\"ACCESS_DENIED\",\"line\":9007199254740991,\"column\":null}]}")
                    .andExpect(status().isNoContent())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(content().string(""));

        verify(byteChefAppPreviewReportFacade).report(
            APP_INSTANCE_ID,
            new ByteChefAppPreviewReportDTO(
                "abc", State.FAILED,
                List.of(
                    new PreviewError(Place.COMPILE, null, 4, 23, "Expected <b>\n"),
                    new PreviewError(Place.CALL, "ACCESS_DENIED", null, null, null))));

        verifyNoInteractions(appInstanceService, permissionService);

        assertThat(loginReference).hasValue("viewer");
    }

    @Test
    void testReportNeedsCsrf() throws Exception {
        MockHttpServletRequestBuilder requestBuilder = post(PREVIEW_REPORTS_PATH, APP_INSTANCE_ID)
            .session(session("viewer"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(REPORT_BODY);

        mockMvc.perform(requestBuilder)
            .andExpect(status().isForbidden());

        verifyNoInteractions(byteChefAppPreviewReportFacade);
    }

    @Test
    void testReportWithoutASessionIsRefused() throws Exception {
        mockMvc.perform(reportRequest(APP_INSTANCE_ID, REPORT_BODY))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(byteChefAppPreviewReportFacade);
    }

    @Test
    void testReportBodyLimit() throws Exception {
        String largestBody = REPORT_BODY + " ".repeat(MAX_REPORT_BYTES - REPORT_BODY.length());

        report(APP_INSTANCE_ID, largestBody + " ")
            .andExpect(status().isContentTooLarge())
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_TOO_LARGE"));

        verifyNoInteractions(byteChefAppPreviewReportFacade);

        report(APP_INSTANCE_ID, largestBody).andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "[]", "{", "{}", "{\"sha256\":\"a\",\"state\":\"RUNNING\"}",
        "{\"sha256\":\"a\",\"state\":\"leakedMarker\",\"errors\":[]}",
        "{\"sha256\":\"a\",\"state\":\"RUNNING\",\"errors\":[],\"leakedMarker\":1}",
        "{\"sha256\":7,\"state\":\"RUNNING\",\"errors\":[]}",
        "{\"sha256\":\"a\",\"state\":\"FAILED\",\"errors\":{}}",
        "{\"sha256\":\"a\",\"state\":\"FAILED\",\"errors\":[\"leakedMarker\"]}",
        "{\"sha256\":\"a\",\"state\":\"FAILED\",\"errors\":[{}]}",
        "{\"sha256\":\"a\",\"state\":\"FAILED\",\"errors\":[{\"place\":\"leakedMarker\"}]}",
        "{\"sha256\":\"a\",\"state\":\"FAILED\",\"errors\":[{\"place\":\"CALL\",\"line\":\"4\"}]}",
        "{\"sha256\":\"a\",\"state\":\"FAILED\",\"errors\":[{\"place\":\"CALL\",\"detail\":{\"a\":1}}]}",
        "{\"sha256\":\"a\",\"state\":\"FAILED\",\"errors\":[{\"place\":\"CALL\",\"leakedMarker\":1}]}"
    })
    void testMalformedReportIs400(String body) throws Exception {
        MvcResult mvcResult = report(APP_INSTANCE_ID, body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_INVALID"))
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        assertThat(response.getContentAsString()).doesNotContain(MARKER);

        verifyNoInteractions(byteChefAppPreviewReportFacade);
    }

    @Test
    void testReportRefusalsAnswerTheSameBodyAsTheCallEndpoint() throws Exception {
        doThrow(new AccessDeniedException("Access Denied")).when(byteChefAppPreviewReportFacade)
            .report(anyLong(), any());

        for (Object appInstanceId : List.of(APP_INSTANCE_ID, "abc")) {
            report(appInstanceId, REPORT_BODY)
                .andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.detail").value("Access denied"));
        }
    }

    @Test
    void testReportForAnUnknownInstanceIs404() throws Exception {
        doThrow(new ConfigurationException("App instance 99 not found", AppErrorType.APP_INSTANCE_NOT_FOUND))
            .when(byteChefAppPreviewReportFacade)
            .report(eq(99L), any());

        report(99L, REPORT_BODY)
            .andExpect(status().isNotFound())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value("APP_INSTANCE_NOT_FOUND"));
    }

    @Test
    void testSelectionAnswersWhatWasStored() throws Exception {
        ByteChefAppPreviewSelectionDTO selection = new ByteChefAppPreviewSelectionDTO(
            "abc", 4, List.of("Button"), List.of("Card"), "secret");

        when(byteChefAppPreviewSelectionFacade.select(APP_INSTANCE_ID, selection)).thenReturn(
            new ByteChefAppPreviewSelectionDTO("abc", 4, List.of("Button"), List.of("Card"), null));

        select("{\"sha256\":\"abc\",\"line\":4,\"names\":[\"Button\"],\"parents\":[\"Card\"],\"column\":\"secret\"}")
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.line").value(4))
            .andExpect(jsonPath("$.names[0]").value("Button"))
            .andExpect(jsonPath("$.parents[0]").value("Card"))
            .andExpect(jsonPath("$.column").isEmpty());
    }

    @Test
    void testTheStoredSelectionIsRead() throws Exception {
        when(byteChefAppPreviewSelectionFacade.fetchSelection(APP_INSTANCE_ID)).thenReturn(Optional.empty());

        mockMvc.perform(get(PREVIEW_SELECTION_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isNoContent());

        when(byteChefAppPreviewSelectionFacade.fetchSelection(APP_INSTANCE_ID)).thenReturn(
            Optional.of(new ByteChefAppPreviewSelectionDTO("abc", 4, List.of("Button"), List.of("Card"), null)));

        mockMvc.perform(get(PREVIEW_SELECTION_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.sha256").value("abc"))
            .andExpect(jsonPath("$.line").value(4));
    }

    @Test
    void testSelectionIsCleared() throws Exception {
        mockMvc.perform(withCsrf(delete(PREVIEW_SELECTION_PATH, APP_INSTANCE_ID)).session(session("viewer")))
            .andExpect(status().isNoContent())
            .andExpect(header().string("Cache-Control", "no-store"));

        verify(byteChefAppPreviewSelectionFacade).clearSelection(APP_INSTANCE_ID);
    }

    @Test
    void testSelectionNeedsCsrfAndASession() throws Exception {
        mockMvc.perform(delete(PREVIEW_SELECTION_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(delete(PREVIEW_SELECTION_PATH, APP_INSTANCE_ID)))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(byteChefAppPreviewSelectionFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "[]", "{}", "{\"sha256\":\"a\",\"names\":[\"A\"],\"parents\":[]}",
        "{\"sha256\":\"a\",\"line\":\"4\",\"names\":[\"A\"],\"parents\":[]}",
        "{\"sha256\":\"a\",\"line\":9007199254740991,\"names\":[\"A\"],\"parents\":[]}",
        "{\"sha256\":\"a\",\"line\":4,\"names\":[{\"leakedMarker\":1}],\"parents\":[]}",
        "{\"sha256\":\"a\",\"line\":4,\"names\":[\"A\"],\"parents\":[],\"leakedMarker\":1}"
    })
    void testMalformedSelectionIs400(String body) throws Exception {
        MvcResult mvcResult = select(body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_INVALID"))
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        assertThat(response.getContentAsString()).doesNotContain(MARKER);

        verifyNoInteractions(byteChefAppPreviewSelectionFacade);
    }

    static Stream<Arguments> appErrors() {
        return Stream.of(
            Arguments.of(AppErrorType.APP_DISABLED, 409),
            Arguments.of(AppErrorType.APP_INSTANCE_NOT_FOUND, 404),
            Arguments.of(AppErrorType.APP_NOT_FOUND, 404),
            Arguments.of(AppErrorType.APP_OPERATION_NOT_ALLOWED, 403),
            Arguments.of(AppErrorType.APP_WORKFLOW_NOT_FOUND, 404),
            Arguments.of(AppErrorType.APP_WORKFLOW_UNAVAILABLE, 409),
            Arguments.of(AppErrorType.APP_WORKFLOW_INPUT_INVALID, 400),
            Arguments.of(AppErrorType.APP_WORKFLOW_RUN_NOT_FOUND, 404),
            Arguments.of(AppErrorType.APP_DATA_TABLE_NOT_FOUND, 404),
            Arguments.of(AppErrorType.APP_DATA_TABLE_UNAVAILABLE, 409),
            Arguments.of(AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, 400),
            Arguments.of(AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND, 404),
            Arguments.of(AppErrorType.APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED, 507),
            Arguments.of(AppErrorType.APP_DATA_TABLE_TIMEOUT, 504),
            Arguments.of(AppErrorType.APP_DATA_TABLE_LINKED_ROW_NOT_FOUND, 400),
            Arguments.of(AppErrorType.APP_DATA_TABLE_ROW_IN_USE, 409),
            Arguments.of(AppErrorType.APP_DATA_TABLE_DELETE_NOT_ALLOWED, 409));
    }

    static Stream<String> queriesAtTheLimits() {
        return Stream.of(
            conditionsQuery(20, 5), conditionsQuery(1, 100), sortsQuery(10), inQuery(500));
    }

    static Stream<String> queriesOverTheLimits() {
        return Stream.of(
            conditionsQuery(21, 1), conditionsQuery(21, 0), conditionsQuery(1, 101), conditionsQuery(17, 6),
            sortsQuery(11), inQuery(501));
    }

    static Stream<String> malformedSummaries() {
        String measures = "\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}]";

        return Stream.of(
            summaryQuery(3, 1, 0), summaryQuery(0, 6, 0), summaryQuery(0, 0, 0), summaryQuery(0, 1, 8), "{}", "null",
            "[]", "{\"measures\":{}}", "{\"measures\":[\"leakedMarker\"]}",
            "{\"leakedMarker\":1," + measures + "}", "{\"offset\":0," + measures + "}",
            "{\"limit\":\"leakedMarker\"," + measures + "}", "{\"timeZone\":1," + measures + "}",
            "{\"groupBy\":{\"column\":\"leakedMarker\"}," + measures + "}",
            "{\"groupBy\":[\"leakedMarker\"]," + measures + "}", "{\"groupBy\":[{}]," + measures + "}",
            "{\"groupBy\":[{\"column\":\"created\",\"unit\":\"month\"}]," + measures + "}",
            "{\"groupBy\":[{\"column\":\"created\",\"unit\":1}]," + measures + "}",
            "{\"groupBy\":[{\"column\":\"created\",\"leakedMarker\":1}]," + measures + "}",
            "{\"groupBy\":[{\"column\":\"customer\",\"labelColumn\":\"leakedMarker\"}]," + measures + "}",
            "{\"sorts\":[{\"column\":\"rows\",\"direction\":\"desc\"}]," + measures + "}",
            measureQuery("\"name\":\"leakedMarker\""), measureQuery("\"function\":\"COUNT\""),
            measureQuery("\"name\":\"leakedMarker\",\"function\":\"count\""),
            measureQuery("\"name\":\" \",\"function\":\"COUNT\""),
            measureQuery("\"name\":\"" + "a".repeat(101) + "\",\"function\":\"COUNT\""),
            measureQuery("\"name\":\"leakedMarker\",\"function\":\"COUNT\",\"column\":\"amount\""),
            measureQuery("\"name\":\"leakedMarker\",\"function\":\"SUM\""),
            measureQuery("\"name\":\"leakedMarker\",\"function\":\"SUM\",\"column\":\" \""),
            measureQuery("\"name\":\"rows\",\"function\":\"COUNT\",\"leakedMarker\":1"));
    }

    static Stream<String> summariesAtTheLimits() {
        return Stream.of(
            summaryQuery(2, 5, 7), measureQuery("\"name\":\"" + "a".repeat(100) + "\",\"function\":\"COUNT\""),
            "{\"groupBy\":[{\"column\":\"status\",\"unit\":null}],\"timeZone\":null,\"measures\":[" +
                "{\"name\":\"rows\",\"function\":\"COUNT\",\"column\":null}]}");
    }

    static Stream<Arguments> iconErrors() {
        return Stream.of(
            Arguments.of(AppErrorType.APP_DISABLED, 409),
            Arguments.of(AppErrorType.APP_ICON_INVALID, 400),
            Arguments.of(AppErrorType.APP_NOT_FOUND, 404));
    }

    static Stream<Arguments> publishedSourceErrors() {
        return Stream.of(
            Arguments.of(AppErrorType.APP_DISABLED, 409),
            Arguments.of(AppErrorType.SOURCE_CHANGED, 409),
            Arguments.of(AppErrorType.SOURCE_FILE_NOT_FOUND, 404),
            Arguments.of(AppErrorType.SOURCE_NOT_PUBLISHED, 404));
    }

    static Stream<Arguments> sourceErrors() {
        return Stream.of(
            Arguments.of(AppErrorType.SOURCE_NOT_ACCEPTED, 409),
            Arguments.of(AppErrorType.SOURCE_FILE_NOT_FOUND, 404));
    }

    static Stream<Exception> unexpectedExceptions() {
        return Stream.of(
            new BadSqlGrammarException("read", "SELECT secret", new SQLException("secret")),
            new IllegalArgumentException("secret"),
            new ConfigurationException("secret", new AbstractErrorType(String.class, 120) {}),
            new ConfigurationException("secret", AppErrorType.APP_EXECUTION_FAILED));
    }

    private static AppInstance appInstance(long id, AppHostingTarget hostingTarget) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(1L);
        appInstance.setEnvironment(Environment.PRODUCTION);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setId(id);
        appInstance.setEnabled(true);
        appInstance.setInVersion(true);
        appInstance.setProjectDeploymentEnabled(true);
        appInstance.setProjectDeploymentId(1L);
        appInstance.setWorkspaceId(7L);

        return appInstance;
    }

    private void assertMalformed(String body) throws Exception {
        MvcResult mvcResult = call(session("viewer"), body)
            .andExpect(status().isBadRequest())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_INVALID"))
            .andExpect(jsonPath("$.errorKey").value(167))
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        assertThat(response.getContentAsString()).hasSizeLessThan(400)
            .doesNotContain(MARKER);

        verifyNoInteractions(appWorkflowExecutionFacade, appTableExecutionFacade);
    }

    private static void assertNothingInternal(MvcResult mvcResult) throws Exception {
        MockHttpServletResponse response = mvcResult.getResponse();

        assertThat(response.getContentAsString()).doesNotContain(
            "secret", "SELECT", "Exception", "com.bytechef", "entityClass", "inputParameters", "trace");
    }

    private void assertSessionIsTheUsers(MockHttpSession session) throws Exception {
        mockMvc.perform(get(SESSION_PRINCIPAL_PATH).session(session))
            .andExpect(status().isOk())
            .andExpect(content().string("User"));

        SecurityContext securityContext = (SecurityContext) session.getAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);

        assertThat(securityContext).isNotNull();

        Authentication authentication = securityContext.getAuthentication();

        assertThat(authentication).isNotNull();
        assertThat(authentication.getName()).isEqualTo("viewer");
    }

    private ResultActions call(MockHttpSession session, String body) throws Exception {
        return call(APP_INSTANCE_ID, session, body);
    }

    private ResultActions call(Object appInstanceId, MockHttpSession session, String body) throws Exception {
        return mockMvc.perform(callRequest(appInstanceId, body).session(session));
    }

    private static MockHttpServletRequestBuilder callRequest(String body) {
        return callRequest(APP_INSTANCE_ID, body);
    }

    private static MockHttpServletRequestBuilder callRequest(Object appInstanceId, String body) {
        return withCsrf(
            post(CALLS_PATH, appInstanceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private AppTableQueryDTO captureQuery() {
        ArgumentCaptor<AppTableQueryDTO> queryArgumentCaptor = ArgumentCaptor.forClass(
            AppTableQueryDTO.class);

        verify(appTableExecutionFacade).list(eq("requests"), isNull(), queryArgumentCaptor.capture());

        return queryArgumentCaptor.getValue();
    }

    private static String conditionsQuery(int groupCount, int filterCount) {
        String filter = "{\"column\":\"note\",\"operation\":\"EMPTY\"}";

        String group = "[" + String.join(",", Collections.nCopies(filterCount, filter)) + "]";

        return "{\"conditions\":[" + String.join(",", Collections.nCopies(groupCount, group)) + "]}";
    }

    private static String inQuery(int valueCount) {
        return "{\"conditions\":[[{\"column\":\"note\",\"operation\":\"IN\",\"value\":[" +
            String.join(",", Collections.nCopies(valueCount, "1")) + "]}]]}";
    }

    private static String listBody(String query) {
        return "{\"method\":\"list\",\"key\":\"requests\",\"query\":" + query + "}";
    }

    private static String measureQuery(String fields) {
        return "{\"measures\":[{" + fields + "}]}";
    }

    private static String summarizeBody(String query) {
        return "{\"method\":\"summarize\",\"key\":\"requests\",\"query\":" + query + "}";
    }

    private static String summaryQuery(int groupCount, int measureCount, int sortCount) {
        String group = "{\"column\":\"note\"}";
        String measure = "{\"name\":\"total\",\"function\":\"SUM\",\"column\":\"amount\"}";
        String sort = "{\"column\":\"note\",\"direction\":\"ASC\"}";

        return "{\"groupBy\":[" + String.join(",", Collections.nCopies(groupCount, group)) +
            "],\"measures\":[" + String.join(",", Collections.nCopies(measureCount, measure)) +
            "],\"sorts\":[" + String.join(",", Collections.nCopies(sortCount, sort)) + "]}";
    }

    private static String sortsQuery(int sortCount) {
        String sort = "{\"column\":\"note\",\"direction\":\"ASC\"}";

        return "{\"sorts\":[" + String.join(",", Collections.nCopies(sortCount, sort)) + "]}";
    }

    private String getForbiddenBody(String appInstanceId) throws Exception {
        MvcResult mvcResult = call(appInstanceId, session("viewer"), LIST_BODY)
            .andExpect(status().isForbidden())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        return response.getContentAsString();
    }

    private ResultActions report(Object appInstanceId, String body) throws Exception {
        return mockMvc.perform(reportRequest(appInstanceId, body).session(session("viewer")));
    }

    private static MockHttpServletRequestBuilder reportRequest(Object appInstanceId, String body) {
        return withCsrf(
            post(PREVIEW_REPORTS_PATH, appInstanceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions select(String body) throws Exception {
        MockHttpServletRequestBuilder requestBuilder = withCsrf(
            post(PREVIEW_SELECTION_PATH, APP_INSTANCE_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));

        return mockMvc.perform(requestBuilder.session(session("viewer")));
    }

    private static MockHttpSession session(String login) {
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_USER"));
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                new org.springframework.security.core.userdetails.User(login, "", authorities), null, authorities));

        MockHttpSession session = new MockHttpSession();

        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);

        return session;
    }

    private static User user(String login) {
        User user = new User();

        user.setActivated(true);
        user.setId("viewer".equals(login) ? 5L : 6L);
        user.setLogin(login);

        return user;
    }

    private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder requestBuilder) {
        return requestBuilder
            .cookie(new Cookie("XSRF-TOKEN", CSRF_TOKEN))
            .header("X-XSRF-TOKEN", CSRF_TOKEN);
    }
}
