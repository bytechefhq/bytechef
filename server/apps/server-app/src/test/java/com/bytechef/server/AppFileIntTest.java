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

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppPreviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.AppPreviewFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.awaitility.Awaitility;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@TestPropertySource(
    properties = {
        "server.tomcat.connection-timeout=2s", "spring.quartz.scheduler-name=appFileScheduler"
    })
@Timeout(120)
class AppFileIntTest extends AbstractAppSignInIntTest {

    private static final byte[] CONTENT = "key=other&column=title&_csrf=x\r\n--x\r\n\0\u00ff"
        .getBytes(StandardCharsets.ISO_8859_1);
    private static final String CSRF_TOKEN = "7b0c0f6e-2f0e-4a53-9d7c-1f6f6c9f3c55";
    private static final long ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
    private static final String KEY = "requests";
    private static final int LARGE_SIZE = 9 * 1024 * 1024;
    private static final int READER_PLACES = 4;
    private static final int STOPPED_READ_SIZE = 32 * 1024 * 1024;

    @Autowired
    private AppDraftFacade appDraftFacade;

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppPreviewFacade appPreviewFacade;

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private long appId;
    private long appInstanceId;
    private String cookies;
    private long dataTableId;
    private HttpClient httpClient;
    private User owner;

    @BeforeEach
    void beforeEach() throws Exception {
        owner = createUser("owner", AuthorityConstants.ADMIN, WorkspaceRole.ADMIN);

        dataTableId = dataTableService.createTable(
            Workspace.DEFAULT_WORKSPACE_ID, "requests_" + System.nanoTime(), null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)),
            ENVIRONMENT_ID);

        TableNeed tableNeed = new TableNeed(
            KEY, Map.of("photo", ColumnType.FILE, "title", ColumnType.STRING),
            Set.of(AppDataTableOperation.values()), null, List.of("title", "photo"), Map.of());

        authenticateAsTenantAdmin(owner.getLogin());

        try {
            ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
                Workspace.DEFAULT_WORKSPACE_ID,
                new ByteChefAppPlanDTO(
                    "Files " + UUID.randomUUID(), null, null, List.of("Requests"), List.of(), List.of()));

            appId = state.appId();
            appInstanceId = state.previewInstanceId();

            appDraftFacade.updateNeeds(
                appId, new AppNeeds(Map.of(), Map.of(KEY, tableNeed), Map.of(), Map.of()));

            AppPreviewDTO appPreviewDTO = appPreviewFacade.setChoices(
                appId, new AppNeedChoices(Map.of(KEY, dataTableId), Map.of(), Map.of(), Map.of()), null);

            assertThat(appPreviewDTO.missingNeeds()).isEmpty();
        } finally {
            SecurityContextHolder.clearContext();
        }

        httpClient = createHttpClient();
        cookies = login(httpClient, owner);
    }

    @AfterEach
    void deleteRows() {
        httpClient.close();

        for (DataTableRow dataTableRow : dataTableRowService.listRows(dataTableId, 100, 0, ENVIRONMENT_ID)) {
            dataTableRowService.deleteRow(dataTableId, dataTableRow.id(), ENVIRONMENT_ID);
        }
    }

    @Test
    void testUploadedFileIsSavedAndReadWithTheSameBytes() throws Exception {
        HttpResponse<String> uploadResponse = upload("%C5%BDaba%201.png", CONTENT);

        assertThat(uploadResponse.statusCode())
            .as(uploadResponse.body())
            .isEqualTo(201);

        JsonNode uploadJsonNode = objectMapper.readTree(uploadResponse.body());

        assertThat(uploadJsonNode.propertyNames())
            .containsExactlyInAnyOrder("uploadId", "name", "size", "type", "isPicture");
        assertThat(uploadJsonNode.path("name")
            .asString()).isEqualTo("\u017daba 1.png");
        assertThat(uploadJsonNode.path("size")
            .asInt()).isEqualTo(CONTENT.length);

        HttpResponse<byte[]> readResponse = read(insertRow(uploadJsonNode));

        assertThat(readResponse.statusCode()).isEqualTo(200);
        assertThat(readResponse.body()).isEqualTo(CONTENT);

        HttpHeaders httpHeaders = readResponse.headers();

        assertThat(httpHeaders.allValues("Cache-Control")).containsExactly("no-store");
        assertThat(httpHeaders.allValues("Content-Disposition"))
            .singleElement()
            .asString()
            .startsWith("attachment;")
            .contains("%C5%BDaba%201.png");
        assertThat(httpHeaders.allValues("Content-Security-Policy")).containsExactly("default-src 'none'; sandbox");
        assertThat(httpHeaders.allValues("Content-Type")).hasSize(1);
        assertThat(httpHeaders.allValues("Cross-Origin-Resource-Policy")).containsExactly("same-origin");
        assertThat(httpHeaders.allValues("X-Content-Type-Options")).containsExactly("nosniff");
    }

    @Test
    void testDangerousNameGivesOneValidHeader() throws Exception {
        HttpResponse<String> uploadResponse = upload("..%2F..%2Fa%22b%0D%0AX%3A%20ann%E2%80%AEgnp.exe", CONTENT);

        assertThat(uploadResponse.statusCode())
            .as(uploadResponse.body())
            .isEqualTo(201);

        HttpResponse<byte[]> readResponse = read(insertRow(objectMapper.readTree(uploadResponse.body())));

        HttpHeaders httpHeaders = readResponse.headers();

        assertThat(readResponse.statusCode()).isEqualTo(200);
        assertThat(httpHeaders.firstValue("X")).isEmpty();
        assertThat(httpHeaders.allValues("Content-Disposition"))
            .singleElement()
            .asString()
            .startsWith("attachment;")
            .matches("[\\x20-\\x7e]+")
            .doesNotContain("..", "%2F", "%0D", "%0A", "%E2%80%AE");
    }

    @Test
    void testLargeFileWithoutALengthPassesTheLimitsOfTheServer() throws Exception {
        byte[] content = new byte[LARGE_SIZE];

        Arrays.fill(content, (byte) 7);

        HttpRequest httpRequest = uploadRequest("large.bin", cookies)
            .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(content)))
            .build();

        HttpResponse<String> uploadResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

        assertThat(uploadResponse.statusCode())
            .as(uploadResponse.body())
            .isEqualTo(201);

        HttpResponse<byte[]> readResponse = read(insertRow(objectMapper.readTree(uploadResponse.body())));

        assertThat(readResponse.body()).isEqualTo(content);
    }

    @Test
    void testBothRoutesNeedASessionAndACsrfToken() throws Exception {
        for (String route : List.of("uploads?key=requests&column=photo", "files")) {
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl() + getPath(route)))
                .header("Content-Type", route.equals("files") ? "application/json" : "application/octet-stream")
                .header("X-ByteChef-File-Name", "photo.png")
                .POST(HttpRequest.BodyPublishers.ofByteArray(CONTENT));

            HttpRequest requestWithoutCsrf = requestBuilder.copy()
                .header("Cookie", cookies)
                .build();
            HttpRequest requestWithoutSession = requestBuilder.copy()
                .header("Cookie", "XSRF-TOKEN=" + CSRF_TOKEN)
                .header("X-XSRF-TOKEN", CSRF_TOKEN)
                .build();

            HttpResponse<String> responseWithoutCsrf = httpClient.send(
                requestWithoutCsrf, HttpResponse.BodyHandlers.ofString());
            HttpResponse<String> responseWithoutSession = httpClient.send(
                requestWithoutSession, HttpResponse.BodyHandlers.ofString());

            assertThat(responseWithoutCsrf.statusCode()).isEqualTo(403);
            assertThat(responseWithoutSession.statusCode()).isEqualTo(401);
        }

        assertThat(countFiles()).isZero();
    }

    @Test
    void testOtherContentTypesAreRefused() throws Exception {
        for (String contentType : List.of(
            "application/json", "application/x-www-form-urlencoded", "multipart/form-data; boundary=x")) {

            byte[] body = "--x\r\nContent-Disposition: form-data; name=\"a\"\r\n\r\nb\r\n--x--\r\n"
                .getBytes(StandardCharsets.US_ASCII);

            String response = exchange(
                createUploadHead(cookies, "Content-Type: " + contentType, "X-ByteChef-File-Name: a.png", body.length),
                body, body.length);

            assertRefused(response, 415, "APP_CALL_INVALID");
        }

        assertRefused(
            exchange(
                createUploadHead(cookies, null, "X-ByteChef-File-Name: a.png", CONTENT.length), CONTENT,
                CONTENT.length),
            415, "APP_CALL_INVALID");

        assertThat(countFiles()).isZero();
    }

    @Test
    void testMissingOrBrokenNameIsRefused() throws Exception {
        for (String nameHeader : Arrays.asList(
            null, "X-ByteChef-File-Name:", "X-ByteChef-File-Name: a%2", "X-ByteChef-File-Name: %BD",
            "X-ByteChef-File-Name: \u00ff.png")) {

            String response = exchange(
                createUploadHead(cookies, "Content-Type: application/octet-stream", nameHeader, CONTENT.length),
                CONTENT, CONTENT.length);

            assertRefused(response, 400, "APP_FILE_NAME_INVALID");
        }

        assertThat(countFiles()).isZero();
    }

    @Test
    void testRefusalsReachASenderWhoIsStillSending() throws Exception {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File file = dataTable.getFile();

        long maxSizeBytes = file.getMaxSizeBytes();
        long maxTotalSizeBytes = file.getMaxTotalSizeBytes();

        file.setMaxSizeBytes(1024);

        try {
            assertRefusedAndClosed(sendLargeUpload(cookies), 413, "APP_FILE_TOO_LARGE");
        } finally {
            file.setMaxSizeBytes(maxSizeBytes);
        }

        assertThat(upload("photo.png", CONTENT)
            .statusCode()).isEqualTo(201);

        file.setMaxTotalSizeBytes(1);

        try {
            assertRefusedAndClosed(sendLargeUpload(cookies), 507, "APP_FILE_SPACE_EXCEEDED");
        } finally {
            file.setMaxTotalSizeBytes(maxTotalSizeBytes);
        }

        User viewer = createUser("viewer", AuthorityConstants.USER, WorkspaceRole.VIEWER);

        assertRefusedAndClosed(sendLargeUpload(login(httpClient, viewer)), 403, "ACCESS_DENIED");

        updateAppStatus(AppStatus.SUSPENDED);

        assertRefusedAndClosed(sendLargeUpload(cookies), 409, "APP_DISABLED");

        updateAppStatus(AppStatus.ACTIVE);

        HttpResponse<String> response = upload("photo.png", new byte[0]);

        for (int index = 0; index < 60 && response.statusCode() != 429; index++) {
            response = upload("photo.png", new byte[0]);
        }

        assertThat(response.statusCode()).isEqualTo(429);

        String limitResponse = sendLargeUpload(cookies);

        assertRefusedAndClosed(limitResponse, 429, "APP_CALL_LIMIT_EXCEEDED");
        assertThat(limitResponse).containsPattern("Retry-After: \\d+");

        assertThat(countFiles()).isEqualTo(1);
    }

    @Test
    void testSilentSenderEndsByTheTimeoutOfTheServer() throws Exception {
        List<Socket> sockets = new ArrayList<>();

        try {
            for (int index = 0; index < 2; index++) {
                Socket socket = openSocket();

                sockets.add(socket);

                OutputStream outputStream = socket.getOutputStream();

                outputStream.write(createUploadHead(100));
                outputStream.write(CONTENT, 0, 10);
                outputStream.flush();
            }

            Awaitility.await()
                .pollInterval(Duration.ofMillis(50))
                .atMost(Duration.ofSeconds(2))
                .until(() -> upload("photo.png", new byte[0]).statusCode() == 429);

            for (Socket socket : sockets) {
                assertThat(readToEnd(socket)).startsWith("HTTP/1.1 408")
                    .contains("Connection: close");
            }
        } finally {
            for (Socket socket : sockets) {
                socket.close();
            }
        }

        assertThat(countFiles()).isZero();

        replaceHttpClient();

        assertThat(upload("photo.png", CONTENT)
            .statusCode()).isEqualTo(201);
    }

    @Test
    void testStoppedReaderLosesTheConnectionAndItsPlace() throws Exception {
        String rowId = insertLargeRow(STOPPED_READ_SIZE);

        List<Socket> sockets = new ArrayList<>();

        try {
            for (int index = 0; index < 2 * READER_PLACES; index++) {
                sockets.add(openStoppedReader(rowId));
            }

            for (Socket socket : sockets.subList(0, READER_PLACES)) {
                assertThat(readToEnd(socket).length()).isLessThan(STOPPED_READ_SIZE);
            }
        } finally {
            for (Socket socket : sockets) {
                socket.close();
            }
        }

        replaceHttpClient();

        HttpResponse<byte[]> readResponse = read(rowId);

        assertThat(readResponse.statusCode()).isEqualTo(200);
        assertThat(readResponse.body()).hasSize(STOPPED_READ_SIZE);
    }

    private static void assertRefused(String response, int statusCode, String errorCode) {
        assertThat(response)
            .startsWith("HTTP/1.1 " + statusCode)
            .contains("\"errorCode\":\"" + errorCode + "\"");
    }

    private static void assertRefusedAndClosed(String response, int statusCode, String errorCode) {
        assertRefused(response, statusCode, errorCode);

        assertThat(response).contains("\r\nConnection: close\r\n");
    }

    private int countFiles() {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM data_table_file WHERE data_table_id = ?", Integer.class, dataTableId);

        return count == null ? -1 : count;
    }

    private byte[] createHead(
        String route, String sessionCookies, @Nullable String contentTypeHeader, @Nullable String nameHeader,
        long contentLength) {

        StringBuilder sb = new StringBuilder();

        sb.append("POST ")
            .append(getPath(route))
            .append(" HTTP/1.1\r\nHost: localhost\r\nCookie: ")
            .append(sessionCookies)
            .append("; XSRF-TOKEN=")
            .append(CSRF_TOKEN)
            .append("\r\nX-XSRF-TOKEN: ")
            .append(CSRF_TOKEN)
            .append("\r\nContent-Length: ")
            .append(contentLength)
            .append("\r\n");

        for (String header : Arrays.asList(contentTypeHeader, nameHeader)) {
            if (header != null) {
                sb.append(header)
                    .append("\r\n");
            }
        }

        sb.append("\r\n");

        return sb.toString()
            .getBytes(StandardCharsets.ISO_8859_1);
    }

    private static String createReadBody(String rowId) {
        return "{\"key\":\"requests\",\"rowId\":\"%s\",\"column\":\"photo\",\"purpose\":\"SAVE\"}".formatted(rowId);
    }

    private byte[] createUploadHead(long contentLength) {
        return createUploadHead(
            cookies, "Content-Type: application/octet-stream", "X-ByteChef-File-Name: photo.png", contentLength);
    }

    private byte[] createUploadHead(
        String sessionCookies, @Nullable String contentTypeHeader, @Nullable String nameHeader, long contentLength) {

        return createHead(
            "uploads?key=requests&column=photo", sessionCookies, contentTypeHeader, nameHeader, contentLength);
    }

    private String exchange(byte[] head, byte[] chunk, long contentLength) throws Exception {
        try (Socket socket = openSocket(); ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<@Nullable IOException> sendingFuture = executorService.submit(
                () -> send(socket, head, chunk, contentLength));

            String response = readFirstResponse(socket);

            socket.close();

            IOException sendingException = sendingFuture.get();

            if (sendingException != null) {
                assertThat(sendingException).isInstanceOf(SocketException.class);
            }

            return response;
        }
    }

    private String getPath(String route) {
        return "/api/automation/internal/bytechef-app-instances/%d/%s".formatted(appInstanceId, route);
    }

    private String insertLargeRow(int size) throws Exception {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File file = dataTable.getFile();

        long maxSizeBytes = file.getMaxSizeBytes();

        file.setMaxSizeBytes(size);

        try {
            HttpResponse<String> uploadResponse = upload("large.bin", new byte[size]);

            assertThat(uploadResponse.statusCode())
                .as(uploadResponse.body())
                .isEqualTo(201);

            return insertRow(objectMapper.readTree(uploadResponse.body()));
        } finally {
            file.setMaxSizeBytes(maxSizeBytes);
        }
    }

    private String insertRow(JsonNode uploadJsonNode) throws Exception {
        String uploadId = uploadJsonNode.path("uploadId")
            .asString();

        HttpRequest httpRequest = jsonRequest(
            "calls",
            "{\"method\":\"insert\",\"key\":\"requests\",\"values\":{\"photo\":{\"uploadId\":\"" + uploadId + "\"}}}");

        HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode())
            .as(response.body())
            .isEqualTo(200);

        JsonNode rowJsonNode = objectMapper.readTree(response.body());

        return rowJsonNode.path("id")
            .asString();
    }

    private HttpRequest jsonRequest(String route, String body) {
        return HttpRequest.newBuilder()
            .uri(URI.create(baseUrl() + getPath(route)))
            .header("Content-Type", "application/json")
            .header("Cookie", cookies + "; XSRF-TOKEN=" + CSRF_TOKEN)
            .header("X-XSRF-TOKEN", CSRF_TOKEN)
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    }

    @SuppressFBWarnings("UNENCRYPTED_SOCKET")
    private Socket openSocket() throws IOException {
        URI uri = URI.create(baseUrl());

        Socket socket = new Socket();

        socket.setReceiveBufferSize(8192);
        socket.setSoTimeout(30_000);
        socket.connect(new InetSocketAddress(uri.getHost(), uri.getPort()));

        return socket;
    }

    private Socket openStoppedReader(String rowId) throws IOException {
        Socket socket = openSocket();

        byte[] body = createReadBody(rowId).getBytes(StandardCharsets.UTF_8);

        OutputStream outputStream = socket.getOutputStream();

        outputStream.write(createHead("files", cookies, "Content-Type: application/json", null, body.length));
        outputStream.write(body);
        outputStream.flush();

        InputStream inputStream = socket.getInputStream();

        assertThat(new String(inputStream.readNBytes(12), StandardCharsets.US_ASCII)).isEqualTo("HTTP/1.1 200");

        return socket;
    }

    private HttpResponse<byte[]> read(String rowId) throws Exception {
        return httpClient.send(jsonRequest("files", createReadBody(rowId)), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static String readFirstResponse(Socket socket) throws IOException {
        InputStream inputStream = socket.getInputStream();
        StringBuilder sb = new StringBuilder();

        while (!sb.toString()
            .endsWith("}")) {

            int value = inputStream.read();

            if (value == -1) {
                break;
            }

            sb.append((char) value);
        }

        return sb.toString();
    }

    private static String readToEnd(Socket socket) throws IOException {
        InputStream inputStream = socket.getInputStream();
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byte[] buffer = new byte[65_536];

        try {
            int count = inputStream.read(buffer);

            while (count != -1) {
                byteArrayOutputStream.write(buffer, 0, count);

                count = inputStream.read(buffer);
            }
        } catch (SocketException socketException) {
            assertThat(socketException).hasMessageContaining("reset");
        }

        return byteArrayOutputStream.toString(StandardCharsets.ISO_8859_1);
    }

    private void replaceHttpClient() {
        httpClient.close();

        httpClient = createHttpClient();
    }

    private static @Nullable IOException send(Socket socket, byte[] head, byte[] chunk, long contentLength) {
        try {
            OutputStream outputStream = socket.getOutputStream();

            outputStream.write(head);

            for (long sentByteCount = 0; sentByteCount < contentLength; sentByteCount += chunk.length) {
                outputStream.write(chunk, 0, (int) Math.min(chunk.length, contentLength - sentByteCount));
            }

            return null;
        } catch (IOException ioException) {
            return ioException;
        }
    }

    private String sendLargeUpload(String sessionCookies) throws Exception {
        byte[] head = createUploadHead(
            sessionCookies, "Content-Type: application/octet-stream", "X-ByteChef-File-Name: photo.png", LARGE_SIZE);

        return exchange(head, new byte[16_384], LARGE_SIZE);
    }

    private void updateAppStatus(AppStatus appStatus) {
        authenticateAsTenantAdmin(owner.getLogin());

        try {
            appFacade.updateAppStatus(appId, appStatus);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private HttpResponse<String> upload(String name, byte[] content) throws Exception {
        HttpRequest httpRequest = uploadRequest(name, cookies)
            .POST(HttpRequest.BodyPublishers.ofByteArray(content))
            .build();

        return httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder uploadRequest(String name, String sessionCookies) {
        return HttpRequest.newBuilder()
            .uri(URI.create(baseUrl() + getPath("uploads?key=requests&column=photo")))
            .header("Content-Type", "application/octet-stream")
            .header("Cookie", sessionCookies + "; XSRF-TOKEN=" + CSRF_TOKEN)
            .header("X-ByteChef-File-Name", name)
            .header("X-XSRF-TOKEN", CSRF_TOKEN);
    }
}
