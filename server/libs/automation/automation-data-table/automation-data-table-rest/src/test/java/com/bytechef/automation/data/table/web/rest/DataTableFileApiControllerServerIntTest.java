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

package com.bytechef.automation.data.table.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.web.rest.config.AutomationDataTableRestTestConfiguration;
import com.bytechef.automation.data.table.web.rest.config.TestClock;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AutomationDataTableRestTestConfiguration.class,
    properties = {
        "openapi.openAPIDefinition.base-path.automation=/api/automation", "server.compression.enabled=true",
        "server.compression.min-response-size=1024"
    },
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DataTableFileApiControllerServerIntTest {

    private static final byte[] CONTENT = new byte[40_000];
    private static final String HEAD_END = "\r\n\r\n";

    static {
        Arrays.fill(CONTENT, (byte) 7);
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestClock testClock;

    @MockitoBean
    private WorkspaceDataTableFacade workspaceDataTableFacade;

    @BeforeEach
    void beforeEach() {
        when(workspaceDataTableFacade.getFileContent(5, 8, "photo", 2)).thenReturn(
            new DataTableFileContent(
                new DataTableFileInfo(3, "data.json", "application/json", CONTENT.length, false), CONTENT));
    }

    @AfterEach
    void afterEach() {
        testClock.advanceWithEachReading(Duration.ZERO);
    }

    @Test
    void testServerSendsTheWholeFile() throws IOException {
        Answer answer = getFile("Connection: close\r\n");

        assertThat(answer.head).startsWith("HTTP/1.1 200")
            .contains("Content-Length: 40000");
        assertThat(answer.body).isEqualTo(CONTENT);
    }

    @Test
    void testServerClosesTheConnectionOfASlowReaderWithoutAnErrorBody() throws IOException {
        testClock.advanceWithEachReading(Duration.ofSeconds(50));

        Answer answer = getFile("");

        assertThat(answer.head).startsWith("HTTP/1.1 200")
            .contains("Content-Length: 40000");
        assertThat(answer.body).isEqualTo(Arrays.copyOf(CONTENT, 16_384));
    }

    @Test
    void testCompressionDoesNotTouchTheWholeFile() throws IOException {
        Answer answer = getFile("Accept-Encoding: gzip\r\nConnection: close\r\n");

        assertNotCompressed(answer);

        assertThat(answer.body).isEqualTo(CONTENT);
    }

    @Test
    void testCompressionDoesNotMakeACutOffFileLookComplete() throws IOException {
        testClock.advanceWithEachReading(Duration.ofSeconds(50));

        Answer answer = getFile("Accept-Encoding: gzip\r\n");

        assertNotCompressed(answer);

        assertThat(answer.body).isEqualTo(Arrays.copyOf(CONTENT, 16_384));
    }

    private static void assertNotCompressed(Answer answer) {
        assertThat(answer.head).startsWith("HTTP/1.1 200")
            .contains("Content-Length: 40000")
            .doesNotContain("Transfer-Encoding", "Content-Encoding");
    }

    @SuppressFBWarnings({
        "OS_OPEN_STREAM", "UNENCRYPTED_SOCKET"
    })
    private Answer getFile(String header) throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            socket.setSoTimeout(10_000);

            String request = "GET /api/automation/internal/data-tables/5/rows/8/files/photo/content?environmentId=2 " +
                "HTTP/1.1\r\nHost: localhost\r\nAccept: */*\r\n" + header + "\r\n";

            OutputStream outputStream = socket.getOutputStream();

            outputStream.write(request.getBytes(StandardCharsets.US_ASCII));

            InputStream inputStream = socket.getInputStream();

            byte[] bytes = inputStream.readAllBytes();

            String text = new String(bytes, StandardCharsets.ISO_8859_1);

            int headEnd = text.indexOf(HEAD_END);

            return new Answer(
                text.substring(0, headEnd), Arrays.copyOfRange(bytes, headEnd + HEAD_END.length(), bytes.length));
        }
    }

    private static final class Answer {

        private final byte[] body;
        private final String head;

        private Answer(String head, byte[] body) {
            this.body = body;
            this.head = head;
        }
    }
}
