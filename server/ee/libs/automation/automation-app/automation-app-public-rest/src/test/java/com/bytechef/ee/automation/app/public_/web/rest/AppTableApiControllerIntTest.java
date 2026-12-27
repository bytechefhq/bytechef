/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.dto.AppFileUploadDTO;
import com.bytechef.ee.automation.app.dto.AppTableDTO;
import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableRows;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppExecutionFacade;
import com.bytechef.ee.automation.app.facade.AppTableExecutionFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowExecutionFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.public_.web.rest.config.AppExecutionRestTestConfiguration;
import com.bytechef.ee.automation.app.public_.web.rest.config.ResponseStreamFilter;
import com.bytechef.ee.automation.app.public_.web.rest.config.TestClock;
import com.bytechef.ee.automation.app.security.AppCallRateLimiter;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.table.AppFilePurpose;
import com.bytechef.exception.AbstractErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.exception.DataTableFileNotSentException;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.Group;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.LinkKey;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort.Direction;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Unit;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.test.context.TestSecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.yaml.snakeyaml.Yaml;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = AppExecutionRestTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(AppTableApiController.class)
class AppTableApiControllerIntTest {

    private static final AppPrincipal APP_PRINCIPAL = new AppPrincipal(
        "public", 1L, 2L, 3L, Environment.PRODUCTION, null);
    private static final String BASE_PATH = "/api/app/v1";
    private static final String DELETE_CALL = "DELETE /tables/orders/rows/12";
    private static final byte[] CONTENT = {
        0, 1, -1
    };
    private static final String FAILED_MESSAGE = "The call failed";
    private static final String FILE_BODY = "{\"rowId\":7,\"column\":\"photo\"}";
    private static final String FILES_CALL = "POST /tables/orders/files";
    private static final String INSERT_CALL = "POST /tables/orders/rows";
    private static final int MAX_REQUEST_BYTES = 2000;
    private static final String OPTIONS_CALL = "POST /tables/orders/options";
    private static final String QUERY_CALL = "POST /tables/orders/rows/query";
    private static final String ROWS_MESSAGE = "'rows' must be ALL or OWN";
    private static final String SUMMARY_BODY = "{\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}]}";
    private static final String SUMMARY_CALL = "POST /tables/orders/summary";
    private static final String UPDATE_CALL = "PATCH /tables/orders/rows/12";
    private static final String UPLOADS_PATH = BASE_PATH + "/tables/orders/uploads";

    @MockitoBean
    private AppCallRateLimiter appCallRateLimiter;

    @MockitoBean
    private AppExecutionFacade appExecutionFacade;

    @MockitoBean
    private ApplicationProperties applicationProperties;

    @Autowired
    private AppTableApiController appTableApiController;

    @MockitoBean
    private AppTableExecutionFacade appTableExecutionFacade;

    @MockitoBean
    private AppWorkflowExecutionFacade appWorkflowExecutionFacade;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    @Autowired
    private TestClock testClock;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.App app = new ApplicationProperties.App();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        bytechefHosting.setMaxRequestBytes(MAX_REQUEST_BYTES);

        when(applicationProperties.getApp()).thenReturn(app);

        when(appTableExecutionFacade.getFile(any(), any(), anyLong(), any(), any()))
            .thenReturn(createFile("cat.png", CONTENT));
        when(appTableExecutionFacade.insert(any(), any(), any())).thenReturn(Map.of("id", 12L));
        when(appTableExecutionFacade.list(any(), any(), any())).thenReturn(new AppTablePageDTO(List.of(), 0));
        when(appTableExecutionFacade.options(any(), any(), any(), any(), anyInt(), anyInt()))
            .thenReturn(new AppTableOptionsDTO(List.of(), false));
        when(appTableExecutionFacade.summarize(any(), any(), any()))
            .thenReturn(new AppTableSummaryDTO(List.of(), false, "UTC"));
        when(appTableExecutionFacade.update(any(), any(), anyLong(), any())).thenReturn(Map.of("id", 12L));
        when(appTableExecutionFacade.uploadFile(any(), any(), any(), any(), any(), any()))
            .thenReturn(new AppFileUploadDTO("upload-1", "cat.png", 3, "image/png", true));

        TestSecurityContextHolder.setAuthentication(new TestingAuthenticationToken(APP_PRINCIPAL, null));
    }

    @AfterEach
    void afterEach() {
        TestSecurityContextHolder.clearContext();
    }

    @Test
    void testGetTablesListsEveryKindOfRowsWithoutTableNamesAndIds() throws Exception {
        when(appTableExecutionFacade.getTables()).thenReturn(
            List.of(
                new AppTableDTO(
                    "orders", AppTableRows.ALL, true,
                    Map.of("title", ColumnType.STRING, "photo", ColumnType.FILE), List.of(),
                    List.of(AppDataTableOperation.READ), Map.of(), false),
                new AppTableDTO(
                    "orders", AppTableRows.OWN, false,
                    Map.of("title", ColumnType.STRING, "customer", ColumnType.LINK), List.of("title", "customer"),
                    List.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE),
                    Map.of("customer", new AppTableDTO.Link(Map.of("name", ColumnType.STRING), "name")), true)));

        mockMvc.perform(get(BASE_PATH + "/tables"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(header().doesNotExist("X-ByteChef-App-Error"))
            .andExpect(
                content().json(
                    """
                        [{"tableKey": "orders", "rows": "ALL", "available": true,
                          "columns": {"title": "STRING", "photo": "FILE"},
                          "writableColumns": [], "operations": ["READ"], "links": {}, "needsUser": false},
                         {"tableKey": "orders", "rows": "OWN", "available": false,
                          "columns": {"title": "STRING", "customer": "LINK"},
                          "writableColumns": ["title", "customer"], "operations": ["READ", "CREATE"],
                          "links": {"customer": {"columns": {"name": "STRING"}, "labelColumn": "name"}},
                          "needsUser": true}]
                        """,
                    JsonCompareMode.STRICT))
            .andExpect(content().string(not(containsString("tableName"))))
            .andExpect(content().string(not(containsString("\"id\""))));

        verifyNoInteractions(appCallRateLimiter);
    }

    @Test
    void testQuerySendsConditionsSortsLimitAndOffset() throws Exception {
        Map<String, Object> customer = new LinkedHashMap<>();

        customer.put("id", 9007199254740993L);
        customer.put("label", "Ana");
        customer.put("values", Map.of("since", java.sql.Date.valueOf(LocalDate.of(2026, 12, 1))));

        Map<String, Object> row = new HashMap<>();

        row.put("id", 12L);
        row.put("title", "Laptop");
        row.put("amount", new BigDecimal("12.500000000"));
        row.put("ordered_on", java.sql.Date.valueOf(LocalDate.of(2026, 12, 24)));
        row.put("created_at", Timestamp.from(Instant.parse("2026-12-24T10:15:30Z")));
        row.put("customer", customer);
        row.put("note", null);

        when(
            appTableExecutionFacade.list(
                "orders", AppTableRows.ALL,
                new AppTableQueryDTO(
                    List.of(
                        List.of(
                            new DataTableRowFilter("title", DataTableRowFilter.Operation.EQUALS, "Laptop"),
                            new DataTableRowFilter("amount", DataTableRowFilter.Operation.BETWEEN, List.of(1, 20))),
                        List.of(new DataTableRowFilter("note", DataTableRowFilter.Operation.EMPTY, null))),
                    List.of(
                        new DataTableRowSort("amount", Direction.DESC), new DataTableRowSort("id", Direction.ASC)),
                    7, 14)))
                        .thenReturn(new AppTablePageDTO(List.of(row), 9007199254740993L));

        perform(
            QUERY_CALL, "ALL",
            """
                {"conditions": [[{"column": "title", "operation": "EQUALS", "value": "Laptop"},
                                 {"column": "amount", "operation": "BETWEEN", "value": [1, 20]}],
                                [{"column": "note", "operation": "EMPTY"}]],
                 "sorts": [{"column": "amount", "direction": "DESC"}, {"column": "id", "direction": "ASC"}],
                 "limit": 7, "offset": 14}
                """)
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-ByteChef-App-Error"))
                .andExpect(
                    content().json(
                        """
                            {"rows": [{"id": 12, "title": "Laptop", "amount": 12.5, "ordered_on": "2026-12-24",
                                       "created_at": "2026-12-24T10:15:30Z", "note": null,
                                       "customer": {"id": "9007199254740993", "label": "Ana",
                                                    "values": {"since": "2026-12-01"}}}],
                             "total": "9007199254740993"}
                            """,
                        JsonCompareMode.STRICT));
    }

    @Test
    void testQueryWithAnEmptyObjectListsFiftyRows() throws Exception {
        perform(QUERY_CALL, "OWN", "{}")
            .andExpect(status().isOk())
            .andExpect(content().json("{\"rows\": [], \"total\": 0}", JsonCompareMode.STRICT));

        verify(appTableExecutionFacade).list(
            "orders", AppTableRows.OWN, new AppTableQueryDTO(List.of(), List.of(), 50, 0));
    }

    @Test
    void testInsertGivesTheRow() throws Exception {
        when(appTableExecutionFacade.insert("orders", AppTableRows.OWN, Map.of("title", "Desk", "customer", 5)))
            .thenReturn(newWrittenRow());

        assertWrittenRow(
            perform(INSERT_CALL, "OWN", "{\"values\": {\"title\": \"Desk\", \"customer\": 5}}")
                .andExpect(status().isCreated()));
    }

    @Test
    void testUpdateGivesTheRow() throws Exception {
        Map<String, Object> values = new HashMap<>();

        values.put("customer", null);

        when(appTableExecutionFacade.update("orders", AppTableRows.ALL, 12L, values)).thenReturn(newWrittenRow());

        assertWrittenRow(
            perform(UPDATE_CALL, "ALL", "{\"values\": {\"customer\": null}}").andExpect(status().isOk()));
    }

    @Test
    void testDeleteHasNoAnswer() throws Exception {
        perform(DELETE_CALL, "OWN", null)
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));

        verify(appTableExecutionFacade).delete("orders", AppTableRows.OWN, 12L);
    }

    @Test
    void testSummarySendsTheWholeQuery() throws Exception {
        Map<String, Object> keys = new LinkedHashMap<>();

        keys.put("ordered_on", java.sql.Date.valueOf(LocalDate.of(2026, 12, 1)));
        keys.put("customer", new LinkKey(5L, "Ana"));

        when(
            appTableExecutionFacade.summarize(
                "orders", AppTableRows.ALL,
                new AppTableSummaryQueryDTO(
                    List.of(
                        List.of(new DataTableRowFilter("title", DataTableRowFilter.Operation.CONTAINS, "top"))),
                    List.of(new GroupColumn("ordered_on", Unit.MONTH), new GroupColumn("customer", null)),
                    List.of(
                        new Measure("total", Function.SUM, "amount"), new Measure("rows", Function.COUNT, null)),
                    List.of(new DataTableRowSort("total", Direction.DESC)), 3, "Europe/Zagreb")))
                        .thenReturn(
                            new AppTableSummaryDTO(
                                List.of(
                                    new Group(
                                        keys,
                                        Map.of("total", new BigDecimal("9007199254740993.000"), "rows", 2L))),
                                true, "Europe/Zagreb"));

        perform(
            SUMMARY_CALL, "ALL",
            """
                {"conditions": [[{"column": "title", "operation": "CONTAINS", "value": "top"}]],
                 "groupBy": [{"column": "ordered_on", "unit": "MONTH"}, {"column": "customer"}],
                 "measures": [{"name": "total", "function": "SUM", "column": "amount"},
                              {"name": "rows", "function": "COUNT"}],
                 "sorts": [{"column": "total", "direction": "DESC"}], "limit": 3, "timeZone": "Europe/Zagreb"}
                """)
                .andExpect(status().isOk())
                .andExpect(
                    content().json(
                        """
                            {"groups": [{"keys": {"ordered_on": "2026-12-01",
                                                  "customer": {"id": 5, "label": "Ana"}},
                                         "values": {"total": "9007199254740993", "rows": 2}}],
                             "isTruncated": true, "timeZone": "Europe/Zagreb"}
                            """,
                        JsonCompareMode.STRICT));
    }

    @Test
    void testOptionsSendsTheWholeQuery() throws Exception {
        Map<String, Object> option = new LinkedHashMap<>();

        option.put("id", 9007199254740993L);
        option.put("label", "Ana");
        option.put(
            "values",
            Map.of(
                "since", java.sql.Date.valueOf(LocalDate.of(2026, 12, 1)), "visits", new BigDecimal("3.000")));

        when(appTableExecutionFacade.options("orders", AppTableRows.OWN, "customer", "an", 5, 10))
            .thenReturn(new AppTableOptionsDTO(List.of(option), true));

        perform(
            OPTIONS_CALL, "OWN", "{\"column\": \"customer\", \"search\": \"an\", \"limit\": 5, \"offset\": 10}")
                .andExpect(status().isOk())
                .andExpect(
                    content().json(
                        """
                            {"options": [{"id": "9007199254740993", "label": "Ana",
                                          "values": {"since": "2026-12-01", "visits": 3}}],
                             "isTruncated": true}
                            """,
                        JsonCompareMode.STRICT));

        perform(OPTIONS_CALL, "OWN", "{\"column\": \"customer\"}").andExpect(status().isOk());

        verify(appTableExecutionFacade).options("orders", AppTableRows.OWN, "customer", null, 50, 0);
    }

    @Test
    void testUploadGivesTheUpload() throws Exception {
        AtomicReference<byte[]> contentReference = new AtomicReference<>();

        when(appTableExecutionFacade.uploadFile(any(), any(), any(), any(), any(), any()))
            .thenAnswer(invocation -> {
                InputStream inputStream = invocation.getArgument(5);

                contentReference.set(inputStream.readAllBytes());

                return new AppFileUploadDTO("upload-1", "cat.png", 3, "image/png", true);
            });

        mockMvc.perform(uploadRequest("?rows=OWN&column=photo"))
            .andExpect(status().isCreated())
            .andExpect(header().stringValues("Cache-Control", "no-store"))
            .andExpect(header().doesNotExist("X-ByteChef-App-Error"))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(
                content().json(
                    """
                        {"uploadId": "upload-1", "name": "cat.png", "size": 3, "type": "image/png",
                         "isPicture": true}
                        """,
                    JsonCompareMode.STRICT));

        assertThat(contentReference.get()).isEqualTo(CONTENT);

        verify(appTableExecutionFacade).uploadFile(
            eq("orders"), eq(AppTableRows.OWN), eq("photo"), eq("\u017daba 1.png"), eq(OptionalLong.of(3)), any());
        verifyNoInteractions(appCallRateLimiter);
    }

    @Test
    void testUploadWithoutALengthTellsNone() throws Exception {
        mockMvc.perform(
            post(UPLOADS_PATH + "?rows=ALL&column=photo")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("X-ByteChef-File-Name", "cat.png"))
            .andExpect(status().isCreated());

        verify(appTableExecutionFacade).uploadFile(
            eq("orders"), eq(AppTableRows.ALL), eq("photo"), eq("cat.png"), eq(OptionalLong.empty()), any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "application/json", "application/x-www-form-urlencoded", "multipart/form-data; boundary=x", "image/png",
        "nothing"
    })
    void testUploadOfAnotherContentTypeIsUnsupported(@Nullable String contentType) throws Exception {
        MockHttpServletRequestBuilder requestBuilder = post(UPLOADS_PATH + "?rows=ALL&column=photo")
            .content(CONTENT)
            .header("X-ByteChef-File-Name", "cat.png");

        if (contentType != null) {
            requestBuilder.header("Content-Type", contentType);
        }

        assertError(mockMvc.perform(requestBuilder), 415, "INVALID_REQUEST");

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "?rows=ALL&column=photo&column=title"
    })
    void testUploadWithAFormBodyIsUnsupportedWhateverItsParametersAre(String query) throws Exception {
        MockHttpServletRequestBuilder requestBuilder = post(UPLOADS_PATH + query)
            .content("rows=ALL&column=photo")
            .contentType(MediaType.APPLICATION_FORM_URLENCODED);

        assertError(mockMvc.perform(requestBuilder), 415, "INVALID_REQUEST");

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "files", "uploads"
    })
    void testMultipartBodyIsRefused(String route) throws Exception {
        MockMultipartFile multipartFile = new MockMultipartFile("file", "cat.png", "image/png", CONTENT);

        assertError(
            mockMvc.perform(
                multipart(BASE_PATH + "/tables/orders/" + route + "?rows=ALL&column=photo").file(multipartFile)
                    .header("X-ByteChef-File-Name", "cat.png")),
            415, "INVALID_REQUEST");

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "?column=photo", "?rows=&column=photo", "?rows=own&column=photo", "?rows=ALL&rows=OWN&column=photo",
        "?rows=ALL&rows=ALL&column=photo"
    })
    void testUploadNeedsRowsOnce(String query) throws Exception {
        assertCallInvalid(mockMvc.perform(uploadRequest(query))).andExpect(jsonPath("$.message").value(ROWS_MESSAGE));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "?rows=ALL", "?rows=ALL&column=", "?rows=ALL&column=photo&column=title"
    })
    void testUploadNeedsAColumnOnce(String query) throws Exception {
        assertCallInvalid(mockMvc.perform(uploadRequest(query)));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", "a%2", "%BD", "my photo.png"
    })
    void testUploadNeedsAValidName(@Nullable String name) throws Exception {
        MockHttpServletRequestBuilder requestBuilder = post(UPLOADS_PATH + "?rows=ALL&column=photo")
            .content(CONTENT)
            .contentType(MediaType.APPLICATION_OCTET_STREAM);

        if (name != null) {
            requestBuilder.header("X-ByteChef-File-Name", name);
        }

        assertError(mockMvc.perform(requestBuilder), 400, "APP_FILE_NAME_INVALID");

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @CsvSource({
        "APP_USER_REQUIRED, 401", "APP_OPERATION_NOT_ALLOWED, 403", "APP_DATA_TABLE_NOT_FOUND, 404",
        "APP_DATA_TABLE_UNAVAILABLE, 409", "APP_DATA_TABLE_REQUEST_INVALID, 400", "APP_FILE_EMPTY, 400",
        "APP_FILE_NAME_INVALID, 400", "APP_FILE_NOT_RECEIVED, 400", "APP_FILE_SPACE_EXCEEDED, 507",
        "APP_FILE_TOO_LARGE, 413"
    })
    void testUploadErrors(String code, int status) throws Exception {
        throwFromFacade(new ConfigurationException("refused", getAppErrorType(code)));

        assertError(mockMvc.perform(uploadRequest("?rows=ALL&column=photo")), status, code)
            .andExpect(jsonPath("$.message").value("refused"));
    }

    @Test
    void testAFileThatDoesNotExistIsNotFound() throws Exception {
        throwFromFacade(new ConfigurationException("refused", AppErrorType.APP_FILE_NOT_FOUND));

        assertError(perform(FILES_CALL, "ALL", FILE_BODY), 404, "APP_FILE_NOT_FOUND")
            .andExpect(header().doesNotExist("Content-Disposition"));
    }

    @Test
    void testAFailedStorageTellsNothing() throws Exception {
        List<RuntimeException> exceptions = List.of(
            new ConfigurationException("not stored", AppErrorType.APP_FILE_NOT_STORED),
            new ConfigurationException("not read", AppErrorType.APP_FILE_NOT_READ),
            new IllegalStateException("table dt_1_7"));

        for (RuntimeException exception : exceptions) {
            throwFromFacade(exception);

            assertError(
                mockMvc.perform(uploadRequest("?rows=ALL&column=photo")), 500, "APP_EXECUTION_FAILED")
                    .andExpect(jsonPath("$.message").value(FAILED_MESSAGE));
            assertError(perform(FILES_CALL, "ALL", FILE_BODY), 500, "APP_EXECUTION_FAILED")
                .andExpect(jsonPath("$.message").value(FAILED_MESSAGE));
        }
    }

    @Test
    void testTooManyUploadsAreRefusedWithRetryAfter() throws Exception {
        throwFromFacade(new AppCallLimitExceededException("Too many files are being uploaded", 17));

        assertError(mockMvc.perform(uploadRequest("?rows=ALL&column=photo")), 429, "APP_CALL_LIMIT_EXCEEDED")
            .andExpect(header().stringValues("Retry-After", "17"))
            .andExpect(jsonPath("$.message").value("Too many files are being uploaded"));
    }

    @ParameterizedTest
    @NullSource
    @EnumSource
    void testReadGivesTheFile(@Nullable AppFilePurpose appFilePurpose) throws Exception {
        String body = appFilePurpose == null
            ? FILE_BODY : "{\"rowId\":\"7\",\"column\":\"photo\",\"purpose\":\"" + appFilePurpose + "\"}";

        perform(FILES_CALL, "OWN", body)
            .andExpect(status().isOk())
            .andExpect(content().bytes(CONTENT))
            .andExpect(header().stringValues("Content-Type", "image/png"))
            .andExpect(header().longValue("Content-Length", 3))
            .andExpect(header().string("Content-Disposition", startsWith("attachment;")))
            .andExpect(header().stringValues("Cache-Control", "no-store"))
            .andExpect(header().stringValues("X-Content-Type-Options", "nosniff"))
            .andExpect(header().stringValues("Content-Security-Policy", "default-src 'none'; sandbox"))
            .andExpect(header().stringValues("Cross-Origin-Resource-Policy", "same-origin"))
            .andExpect(header().doesNotExist("X-ByteChef-App-Error"));

        verify(appTableExecutionFacade).getFile("orders", AppTableRows.OWN, 7L, "photo", appFilePurpose);
        verifyNoInteractions(appCallRateLimiter);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}", "{\"rowId\":7}", "{\"column\":\"photo\"}", "{\"rowId\":\"a\",\"column\":\"photo\"}",
        "{\"rowId\":7,\"column\":\"\"}", "{\"rowId\":7,\"column\":\"photo\",\"purpose\":null}",
        "{\"rowId\":7,\"column\":\"photo\",\"purpose\":\"show\"}",
        "{\"rowId\":7,\"column\":\"photo\",\"key\":\"orders\"}"
    })
    void testMalformedReadIsRefused(String body) throws Exception {
        assertCallInvalid(perform(FILES_CALL, "ALL", body));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @Test
    @Timeout(60)
    void testReadKeepsItsPlaceUntilTheBytesAreWritten() throws Exception {
        CountDownLatch writingLatch = new CountDownLatch(4);
        CountDownLatch finishLatch = new CountDownLatch(1);
        List<Future<ResultActions>> futures = new ArrayList<>();
        SecurityContext securityContext = TestSecurityContextHolder.getContext();

        try (ExecutorService executorService = Executors.newFixedThreadPool(4)) {
            try {
                for (int index = 0; index < 4; index++) {
                    futures.add(
                        executorService.submit(
                            () -> {
                                TestSecurityContextHolder.setContext(securityContext);

                                return readInto(new BlockingOutputStream(writingLatch, finishLatch));
                            }));
                }

                writingLatch.await();

                assertError(perform(FILES_CALL, "ALL", FILE_BODY), 429, "APP_CALL_LIMIT_EXCEEDED")
                    .andExpect(header().stringValues("Retry-After", "2"))
                    .andExpect(header().doesNotExist("Content-Disposition"))
                    .andExpect(
                        jsonPath("$.message").value("Too many files are being opened. Try again in a moment."));

                verify(appTableExecutionFacade, times(4)).getFile("orders", AppTableRows.ALL, 7L, "photo", null);
            } finally {
                finishLatch.countDown();
            }

            for (Future<ResultActions> future : futures) {
                ResultActions resultActions = future.get();

                resultActions.andExpect(status().isOk());
            }
        }

        perform(FILES_CALL, "ALL", FILE_BODY).andExpect(status().isOk());
    }

    @Test
    void testPlaceIsFreeAfterTheReaderHungUp() throws Exception {
        for (int index = 0; index < 11; index++) {
            readInto(new BrokenOutputStream(new IOException("Broken pipe")))
                .andExpect(content().string(""))
                .andExpect(header().doesNotExist("X-ByteChef-App-Error"));
        }

        perform(FILES_CALL, "ALL", FILE_BODY).andExpect(status().isOk());
    }

    @Test
    void testSlowReaderLosesItsPlaceAfterTwoMinutes() throws Exception {
        byte[] content = new byte[40_000];

        Arrays.fill(content, (byte) 7);

        when(appTableExecutionFacade.getFile(any(), any(), anyLong(), any(), any()))
            .thenReturn(createFile("cat.png", content));

        for (int index = 0; index < 11; index++) {
            SlowOutputStream outputStream = new SlowOutputStream();

            assertThatExceptionOfType(DataTableFileNotSentException.class)
                .isThrownBy(() -> readInto(outputStream));

            assertThat(outputStream.toByteArray()).isEqualTo(Arrays.copyOf(content, 16_384));
        }

        perform(FILES_CALL, "ALL", FILE_BODY)
            .andExpect(status().isOk())
            .andExpect(content().bytes(content));
    }

    @ParameterizedTest
    @ValueSource(longs = {
        12L, -3L, 9007199254740993L, Long.MAX_VALUE
    })
    void testRowIdsInTheAddress(long rowId) throws Exception {
        perform("PATCH /tables/orders/rows/" + rowId, "ALL", "{\"values\": {}}").andExpect(status().isOk());
        perform("DELETE /tables/orders/rows/" + rowId, "ALL", null).andExpect(status().isNoContent());

        verify(appTableExecutionFacade).update("orders", AppTableRows.ALL, rowId, Map.of());
        verify(appTableExecutionFacade).delete("orders", AppTableRows.ALL, rowId);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "abc", "1.5", "12345678901234567890", "9999999999999999999", "+1", "0x1"
    })
    void testOtherRowIdsAreRefused(String rowId) throws Exception {
        assertCallInvalid(perform("PATCH /tables/orders/rows/" + rowId, "ALL", "{\"values\": {}}"))
            .andExpect(jsonPath("$.message").value("'rowId' must be a row id"));
        assertCallInvalid(perform("DELETE /tables/orders/rows/" + rowId, "ALL", null))
            .andExpect(jsonPath("$.message").value("'rowId' must be a row id"));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @MethodSource("bodyCalls")
    void testUnreadableBodiesAreRefused(String call, String body) throws Exception {
        String unknownFieldBody = "{\"query\": {}, " + body.substring(1);

        if ("{}".equals(body)) {
            unknownFieldBody = "{\"query\": {}}";
        }

        List<String> refusedBodies = List.of(
            unknownFieldBody, "{\"limit\": 1, \"limit\": 1}", body + " {}", body + " x", "[" + body + "]", "null",
            "", "{");

        for (String refusedBody : refusedBodies) {
            assertCallInvalid(perform(call, "ALL", refusedBody));
        }

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @MethodSource("bodyCalls")
    void testABodyOverTheLimitIsTooLarge(String call, String body) throws Exception {
        String paddedBody = body + " ".repeat(MAX_REQUEST_BYTES - body.length());

        perform(call, "ALL", paddedBody).andExpect(status().is2xxSuccessful());

        assertError(perform(call, "ALL", paddedBody + " "), 413, "APP_CALL_TOO_LARGE");
    }

    @ParameterizedTest
    @MethodSource("bodyCalls")
    void testABodyThatIsNotJsonIsUnsupported(String call, String body) throws Exception {
        for (String contentType : List.of(
            "text/plain", "application/x-www-form-urlencoded", "application/problem+json", "application/*", "json")) {

            MockHttpServletRequestBuilder requestBuilder = newRequest(call).queryParam("rows", "ALL")
                .header("Content-Type", contentType)
                .content(body);

            assertError(mockMvc.perform(requestBuilder), 415, "INVALID_REQUEST");
        }

        assertError(mockMvc.perform(newRequest(call).queryParam("rows", "ALL")), 415, "INVALID_REQUEST");

        verifyNoInteractions(appCallRateLimiter, appTableExecutionFacade);

        mockMvc.perform(
            newRequest(call).queryParam("rows", "ALL")
                .header("Content-Type", "application/json;charset=UTF-8")
                .content(body))
            .andExpect(status().is2xxSuccessful());
    }

    @ParameterizedTest
    @MethodSource("calls")
    void testRowsMustBeAllOrOwn(String call, String body) throws Exception {
        List<List<String>> refusedRows = List.of(
            List.of(), List.of(""), List.of("own"), List.of("MINE"), List.of("ALL", "OWN"), List.of("ALL,OWN"),
            List.of(" ALL"));

        for (List<String> rows : refusedRows) {
            MockHttpServletRequestBuilder requestBuilder = newRequest(call, body);

            if (!rows.isEmpty()) {
                requestBuilder.queryParam("rows", rows.toArray(new String[0]));
            }

            assertCallInvalid(mockMvc.perform(requestBuilder)).andExpect(jsonPath("$.message").value(ROWS_MESSAGE));
        }

        verifyNoInteractions(appTableExecutionFacade);
    }

    @Test
    void testParametersThatCannotBeReadAreRefused() {
        MockHttpServletRequest unreadableRequest = new MockHttpServletRequest() {

            @Override
            public String[] getParameterValues(String name) {
                throw new IllegalStateException("Invalid parameters");
            }
        };

        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(() -> appTableApiController.deleteRow("orders", "12", unreadableRequest))
            .withMessage(ROWS_MESSAGE)
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(AppErrorType.APP_CALL_INVALID.getErrorKey());
    }

    @ParameterizedTest
    @MethodSource("countedCalls")
    void testEveryCallIsCountedOnce(String call, String body) throws Exception {
        perform(call, "ALL", body).andExpect(status().is2xxSuccessful());

        verify(appCallRateLimiter).countCall(APP_PRINCIPAL);
        verifyNoMoreInteractions(appCallRateLimiter);
    }

    @ParameterizedTest
    @MethodSource("countedCalls")
    void testACallOverTheLimitIsRefusedBeforeItsBodyIsRead(String call, String body) throws Exception {
        doThrow(new AppCallLimitExceededException(17)).when(appCallRateLimiter)
            .countCall(APP_PRINCIPAL);

        String tooLargeBody = body == null ? null : body + " ".repeat(MAX_REQUEST_BYTES);

        assertError(perform(call, "ALL", tooLargeBody), 429, "APP_CALL_LIMIT_EXCEEDED")
            .andExpect(header().string("Retry-After", "17"));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @Test
    void testASummaryWithoutAPlaceIsRefusedWithRetryAfter() throws Exception {
        when(appTableExecutionFacade.summarize(any(), any(), any()))
            .thenThrow(new AppCallLimitExceededException("The server is busy, try again later", 1));

        assertError(perform(SUMMARY_CALL, "ALL", SUMMARY_BODY), 429, "APP_CALL_LIMIT_EXCEEDED")
            .andExpect(header().string("Retry-After", "1"))
            .andExpect(jsonPath("$.message").value("The server is busy, try again later"));
    }

    @ParameterizedTest
    @CsvSource({
        "APP_USER_REQUIRED, 401", "APP_OPERATION_NOT_ALLOWED, 403", "APP_DATA_TABLE_NOT_FOUND, 404",
        "APP_DATA_TABLE_ROW_NOT_FOUND, 404", "APP_DATA_TABLE_ROW_IN_USE, 409", "APP_DATA_TABLE_UNAVAILABLE, 409",
        "APP_DATA_TABLE_REQUEST_INVALID, 400", "APP_DATA_TABLE_TIMEOUT, 504",
        "APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED, 507"
    })
    void testAppErrors(String code, int status) throws Exception {
        for (Arguments callArguments : calls().toList()) {
            Object[] arguments = callArguments.get();

            throwFromFacade(new ConfigurationException("refused", getAppErrorType(code)));

            assertError(perform((String) arguments[0], "ALL", (String) arguments[1]), status, code)
                .andExpect(jsonPath("$.message").value("refused"));
        }
    }

    @Test
    void testUnexpectedExceptionsTellNothing() throws Exception {
        AbstractErrorType otherErrorType = new AbstractErrorType(String.class, 100) {};

        List<RuntimeException> exceptions = List.of(
            new IllegalStateException("table dt_1_7"), new ConfigurationException("table dt_1_7", otherErrorType),
            new ExecutionException("table dt_1_7", otherErrorType));

        for (RuntimeException exception : exceptions) {
            throwFromFacade(exception);

            for (Arguments callArguments : calls().toList()) {
                Object[] arguments = callArguments.get();

                assertError(
                    perform((String) arguments[0], "ALL", (String) arguments[1]), 500, "APP_EXECUTION_FAILED")
                        .andExpect(jsonPath("$.message").value(FAILED_MESSAGE));
            }

            assertError(mockMvc.perform(get(BASE_PATH + "/tables")), 500, "APP_EXECUTION_FAILED")
                .andExpect(jsonPath("$.message").value(FAILED_MESSAGE));
        }
    }

    @ParameterizedTest
    @MethodSource("disconnections")
    void testACallerWhoHangsUpGetsNoAnswerAndNoErrorIsLogged(IOException exception) throws Exception {
        List<MockHttpServletRequestBuilder> requestBuilders = new ArrayList<>();

        for (Arguments callArguments : bodyCalls().toList()) {
            Object[] arguments = callArguments.get();

            requestBuilders.add(newRequest((String) arguments[0], (String) arguments[1]).queryParam("rows", "ALL"));
        }

        requestBuilders.add(get(BASE_PATH + "/tables"));
        requestBuilders.add(uploadRequest("?rows=ALL&column=photo"));

        Logger logger = (Logger) LoggerFactory.getLogger(AppTableApiController.class);
        Logger rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        Level level = logger.getLevel();

        listAppender.start();
        rootLogger.addAppender(listAppender);
        logger.setLevel(Level.DEBUG);

        try {
            for (MockHttpServletRequestBuilder requestBuilder : requestBuilders) {
                BrokenOutputStream outputStream = new BrokenOutputStream(exception);

                listAppender.list.clear();

                mockMvc
                    .perform(requestBuilder.requestAttr(ResponseStreamFilter.OUTPUT_STREAM_ATTRIBUTE, outputStream))
                    .andExpect(content().string(""))
                    .andExpect(header().doesNotExist("X-ByteChef-App-Error"));

                assertThat(outputStream.writeCount).isEqualTo(1);
                assertThat(listAppender.list)
                    .filteredOn(event -> AppTableApiController.class.getName()
                        .equals(event.getLoggerName()))
                    .hasSize(1);
                assertThat(listAppender.list)
                    .filteredOn(event -> event.getLevel()
                        .isGreaterOrEqual(Level.WARN))
                    .isEmpty();
            }
        } finally {
            logger.setLevel(level);
            rootLogger.detachAppender(listAppender);
        }
    }

    @Test
    void testARefusedCallIsLoggedWithoutAStackTrace() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(AppTableApiController.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        Level level = logger.getLevel();

        listAppender.start();
        logger.addAppender(listAppender);
        logger.setLevel(Level.DEBUG);

        try {
            throwFromFacade(new IllegalArgumentException("run by ByteChef"));

            assertError(mockMvc.perform(get(BASE_PATH + "/tables")), 400, "INVALID_REQUEST");

            assertThat(listAppender.list).singleElement()
                .satisfies(loggingEvent -> {
                    assertThat(loggingEvent.getLevel()).isEqualTo(Level.DEBUG);
                    assertThat(loggingEvent.getFormattedMessage()).contains("run by ByteChef");
                    assertThat(loggingEvent.getThrowableProxy()).isNull();
                });
        } finally {
            logger.setLevel(level);
            logger.detachAppender(listAppender);
        }
    }

    @Test
    void testAnAppRunByByteChefIsRefused() throws Exception {
        throwFromFacade(new IllegalArgumentException("table dt_1_7"));

        assertError(perform(QUERY_CALL, "ALL", "{}"), 400, "INVALID_REQUEST")
            .andExpect(jsonPath("$.message").value("The request could not be carried out"));
        assertError(mockMvc.perform(get(BASE_PATH + "/tables")), 400, "INVALID_REQUEST")
            .andExpect(jsonPath("$.message").value("The request could not be carried out"));

        throwFromFacade(new AccessDeniedException("The app is run by ByteChef and needs a signed-in user"));

        assertError(perform(QUERY_CALL, "ALL", "{}"), 403, "ACCESS_DENIED");
        assertError(mockMvc.perform(get(BASE_PATH + "/tables")), 403, "ACCESS_DENIED");
    }

    @ParameterizedTest
    @CsvSource({
        "PUT, /tables, 405", "POST, /tables, 405", "GET, /tables/orders/rows, 405",
        "DELETE, /tables/orders/rows, 405", "GET, /tables/orders/rows/12, 405", "PUT, /tables/orders/rows/12, 405",
        "GET, /tables/orders/rows/query, 405", "GET, /tables/orders/summary, 405",
        "GET, /tables/orders/options, 405", "GET, /tables/orders/uploads, 405", "PUT, /tables/orders/uploads, 405",
        "GET, /tables/orders/files, 405", "DELETE, /tables/orders/files, 405", "GET, /tables/orders/files/7, 404",
        "POST, /tables/orders/uploads/, 404", "GET, /tables/, 404", "GET, /tables/orders, 404",
        "POST, /tables/orders, 404", "GET, /tables/orders/rows/12/more, 404", "POST, /tables/orders/rows/, 404",
        "POST, /tables/orders/totals, 404"
    })
    void testOtherMethodsAndPathsHaveTheErrorForm(String method, String path, int status) throws Exception {
        assertError(
            mockMvc.perform(request(HttpMethod.valueOf(method), BASE_PATH + path)), status, "INVALID_REQUEST");

        verifyNoInteractions(appCallRateLimiter, appTableExecutionFacade);
    }

    @Test
    void testAnotherMethodNamesTheAllowedOnes() throws Exception {
        mockMvc.perform(get(BASE_PATH + "/tables/orders/rows/12"))
            .andExpect(header().string("Allow", "DELETE,PATCH"));
        mockMvc.perform(post(BASE_PATH + "/tables"))
            .andExpect(header().string("Allow", "GET"));

        for (String path : List.of("/tables/orders/summary", "/tables/orders/uploads", "/tables/orders/files")) {
            mockMvc.perform(get(BASE_PATH + path))
                .andExpect(header().string("Allow", "POST"));
        }
    }

    @Test
    void testAnswersAreJsonWhateverIsAccepted() throws Exception {
        mockMvc.perform(
            newRequest(QUERY_CALL, "{}").queryParam("rows", "ALL")
                .header("Accept", "text/html"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON));

        assertError(
            mockMvc.perform(newRequest(QUERY_CALL, "{}").header("Accept", "text/html")), 400, "APP_CALL_INVALID");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTheApiDescriptionHasExactlyTheRoutesOfTheController() throws IOException {
        Map<String, Object> description = new Yaml().load(Files.readString(Path.of("openapi.yaml")));

        Map<String, Map<String, Object>> paths = (Map<String, Map<String, Object>>) description.get("paths");
        Set<String> describedRoutes = new TreeSet<>();

        for (Map.Entry<String, Map<String, Object>> entry : paths.entrySet()) {
            String path = entry.getKey();

            if (path.equals("/tables") || path.startsWith("/tables/")) {
                Map<String, Object> operations = entry.getValue();

                for (String method : operations.keySet()) {
                    describedRoutes.add(method.toUpperCase(Locale.ROOT) + " " + BASE_PATH + path);
                }
            }
        }

        Set<String> registeredRoutes = new TreeSet<>();
        Map<RequestMappingInfo, HandlerMethod> handlerMethods = requestMappingHandlerMapping.getHandlerMethods();

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMethods.entrySet()) {
            HandlerMethod handlerMethod = entry.getValue();
            RequestMappingInfo requestMappingInfo = entry.getKey();

            if (AppTableApiController.class.equals(handlerMethod.getBeanType())) {
                requestMappingInfo.getMethodsCondition()
                    .getMethods()
                    .forEach(
                        method -> requestMappingInfo.getPatternValues()
                            .forEach(pattern -> registeredRoutes.add(method + " " + pattern)));
            }
        }

        assertThat(registeredRoutes).hasSize(9)
            .isEqualTo(describedRoutes);
    }

    private static ResultActions assertCallInvalid(ResultActions resultActions) throws Exception {
        return assertError(resultActions, 400, "APP_CALL_INVALID");
    }

    private static ResultActions assertError(ResultActions resultActions, int status, String code) throws Exception {
        return resultActions.andExpect(status().is(status))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(header().string("X-ByteChef-App-Error", "true"))
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$.code").value(code))
            .andExpect(jsonPath("$.message").isNotEmpty());
    }

    private static void assertWrittenRow(ResultActions resultActions) throws Exception {
        resultActions.andExpect(
            content().json(
                """
                    {"id": "9007199254740993", "title": "Desk", "ordered_on": "2026-12-24",
                     "created_at": "2026-12-24T10:15:30Z", "amount": "9007199254740993",
                     "customer": {"id": 5, "label": "Ana", "values": {"since": "2026-12-01"}}}
                    """,
                JsonCompareMode.STRICT));
    }

    private static Stream<Arguments> bodyCalls() {
        return Stream.of(
            Arguments.of(QUERY_CALL, "{}"), Arguments.of(INSERT_CALL, "{\"values\": {}}"),
            Arguments.of(UPDATE_CALL, "{\"values\": {}}"), Arguments.of(SUMMARY_CALL, SUMMARY_BODY),
            Arguments.of(OPTIONS_CALL, "{\"column\": \"customer\"}"), Arguments.of(FILES_CALL, FILE_BODY));
    }

    private static Stream<Arguments> calls() {
        return Stream.concat(bodyCalls(), Stream.of(Arguments.of(DELETE_CALL, null)));
    }

    private static Stream<Arguments> countedCalls() {
        return calls().filter(arguments -> !FILES_CALL.equals(arguments.get()[0]));
    }

    private static DataTableFileContent createFile(String name, byte[] content) {
        return new DataTableFileContent(new DataTableFileInfo(3, name, "image/png", content.length, true), content);
    }

    private static Stream<IOException> disconnections() {
        return Stream.of(new IOException("Broken pipe"), new AsyncRequestNotUsableException("Response not usable"));
    }

    private static AppErrorType getAppErrorType(String name) throws ReflectiveOperationException {
        return (AppErrorType) AppErrorType.class.getField(name)
            .get(null);
    }

    private static MockHttpServletRequestBuilder newRequest(String call) {
        String[] parts = call.split(" ");
        String path = BASE_PATH + parts[1];

        return switch (parts[0]) {
            case "DELETE" -> delete(path);
            case "PATCH" -> patch(path);
            default -> post(path);
        };
    }

    private static MockHttpServletRequestBuilder newRequest(String call, String body) {
        MockHttpServletRequestBuilder requestBuilder = newRequest(call);

        return body == null
            ? requestBuilder : requestBuilder.contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private static Map<String, Object> newWrittenRow() {
        return Map.of(
            "id", 9007199254740993L, "title", "Desk", "ordered_on",
            java.sql.Date.valueOf(LocalDate.of(2026, 12, 24)), "created_at",
            Timestamp.from(Instant.parse("2026-12-24T10:15:30Z")), "amount",
            new BigDecimal("9007199254740993.000000000"), "customer",
            Map.of(
                "id", 5L, "label", "Ana", "values",
                Map.of("since", java.sql.Date.valueOf(LocalDate.of(2026, 12, 1)))));
    }

    private ResultActions readInto(OutputStream outputStream) throws Exception {
        return mockMvc.perform(
            newRequest(FILES_CALL, FILE_BODY)
                .queryParam("rows", "ALL")
                .requestAttr(ResponseStreamFilter.OUTPUT_STREAM_ATTRIBUTE, outputStream));
    }

    private ResultActions perform(String call, String rows, String body) throws Exception {
        return mockMvc.perform(newRequest(call, body).queryParam("rows", rows));
    }

    private void throwFromFacade(RuntimeException exception) {
        doThrow(exception).when(appTableExecutionFacade)
            .delete(any(), any(), anyLong());
        doThrow(exception).when(appTableExecutionFacade)
            .getFile(any(), any(), anyLong(), any(), any());
        doThrow(exception).when(appTableExecutionFacade)
            .getTables();
        doThrow(exception).when(appTableExecutionFacade)
            .insert(any(), any(), any());
        doThrow(exception).when(appTableExecutionFacade)
            .list(any(), any(), any());
        doThrow(exception).when(appTableExecutionFacade)
            .options(any(), any(), any(), any(), anyInt(), anyInt());
        doThrow(exception).when(appTableExecutionFacade)
            .summarize(any(), any(), any());
        doThrow(exception).when(appTableExecutionFacade)
            .update(any(), any(), anyLong(), any());
        doThrow(exception).when(appTableExecutionFacade)
            .uploadFile(any(), any(), any(), any(), any(), any());
    }

    private static MockHttpServletRequestBuilder uploadRequest(String query) {
        return post(UPLOADS_PATH + query)
            .content(CONTENT)
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header("X-ByteChef-File-Name", "%C5%BDaba%201.png");
    }

    private static final class BlockingOutputStream extends ByteArrayOutputStream {

        private final CountDownLatch finishLatch;
        private final CountDownLatch writingLatch;

        private BlockingOutputStream(CountDownLatch writingLatch, CountDownLatch finishLatch) {
            this.finishLatch = finishLatch;
            this.writingLatch = writingLatch;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            writingLatch.countDown();

            try {
                finishLatch.await();
            } catch (InterruptedException interruptedException) {
                throw new IllegalStateException(interruptedException);
            }

            super.write(bytes, offset, length);
        }
    }

    private static final class BrokenOutputStream extends OutputStream {

        private final IOException exception;
        private int writeCount;

        private BrokenOutputStream(IOException exception) {
            this.exception = exception;
        }

        @Override
        public void write(int value) throws IOException {
            writeCount++;

            throw exception;
        }
    }

    private final class SlowOutputStream extends ByteArrayOutputStream {

        @Override
        public void write(byte[] bytes, int offset, int length) {
            super.write(bytes, offset, length);

            testClock.advance(Duration.ofSeconds(61));
        }
    }
}
