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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.data.table.configuration.exception.WorkspaceDataTableErrorType;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.web.rest.config.AutomationDataTableRestTestConfiguration;
import com.bytechef.automation.data.table.web.rest.config.ResponseStreamFilter;
import com.bytechef.automation.data.table.web.rest.config.TestClock;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.exception.DataTableFileNotSentException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = AutomationDataTableRestTestConfiguration.class)
@WebMvcTest(
    value = DataTableFileApiController.class,
    properties = "openapi.openAPIDefinition.base-path.automation=/api/automation")
@WithMockUser
class DataTableFileApiControllerIntTest {

    private static final byte[] CONTENT = {
        0, 1, -1
    };
    private static final String URL =
        "/api/automation/internal/data-tables/5/rows/8/files/photo/content?environmentId=2";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestClock testClock;

    @MockitoBean
    private WorkspaceDataTableFacade workspaceDataTableFacade;

    @Test
    void testGetFileAnswersWithTheContentAsAnAttachment() throws Exception {
        stubFile("page.html", "text/html");

        mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(content().bytes(CONTENT))
            .andExpect(header().stringValues("Content-Type", "text/html"))
            .andExpect(header().stringValues("X-Content-Type-Options", "nosniff"))
            .andExpect(header().stringValues("Cache-Control", "no-store"))
            .andExpect(header().stringValues("Content-Security-Policy", "default-src 'none'; sandbox"))
            .andExpect(header().stringValues("Cross-Origin-Resource-Policy", "same-origin"));

        assertThat(getContentDisposition().getFilename()).isEqualTo("page.html");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a\"b\r\nX: y.html", "\u017daba.png"
    })
    void testGetFileKeepsEveryNameInOneValidHeader(String name) throws Exception {
        stubFile(name, "image/png");

        ContentDisposition contentDisposition = getContentDisposition();

        assertThat(contentDisposition.isAttachment()).isTrue();
        assertThat(contentDisposition.getFilename()).isEqualTo(name);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "image", "image/*", "not a type", "image/png\r\nX: y", "text/plain;charset=unknown"
    })
    void testGetFileWithAnUnusableTypeAnswersWithOctetStream(String mimeType) throws Exception {
        stubFile("cat.png", mimeType);

        mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(header().stringValues("Content-Type", "application/octet-stream"))
            .andExpect(content().bytes(CONTENT));
    }

    @ParameterizedTest
    @CsvSource({
        "text/plain;a=b, text/plain", "text/plain;charset=UTF-8;a=b, text/plain;charset=UTF-8"
    })
    void testGetFileSendsNoOtherParameterOfTheTypeThanTheCharset(String mimeType, String contentType)
        throws Exception {

        stubFile("notes.txt", mimeType);

        mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(header().stringValues("Content-Type", contentType));
    }

    @Test
    void testGetFileSendsNoLineBreakOfTheType() throws Exception {
        stubFile("notes.txt", "text/plain;a=\"b\r\nX: y\"");

        mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(header().stringValues("Content-Type", "text/plain"));
    }

    @Test
    void testGetFileOfAMissingFileIsNotFound() throws Exception {
        when(workspaceDataTableFacade.getFileContent(5, 8, "photo", 2)).thenThrow(
            new NotFoundException("The file does not exist", WorkspaceDataTableErrorType.FILE_NOT_FOUND));

        mockMvc.perform(get(URL))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("The file does not exist"));
    }

    @Test
    void testGetFileWithoutRightsIsForbidden() throws Exception {
        when(workspaceDataTableFacade.getFileContent(5, 8, "photo", 2)).thenThrow(
            new AccessDeniedException("Access Denied"));

        mockMvc.perform(get(URL))
            .andExpect(status().isForbidden());
    }

    @Test
    void testGetFileThatCannotBeReadIsAServerError() throws Exception {
        when(workspaceDataTableFacade.getFileContent(5, 8, "photo", 2)).thenThrow(
            new DataTableException("The file could not be read", DataTableErrorType.FILE_NOT_READ));

        mockMvc.perform(get(URL))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.detail").value("The file could not be read"))
            .andExpect(jsonPath("$.entityClass").value("DataTableErrorType"))
            .andExpect(jsonPath("$.errorKey").value(126));
    }

    @Test
    void testGetFileLeavesOtherErrorsToTheGlobalHandling() throws Exception {
        when(workspaceDataTableFacade.getFileContent(5, 8, "photo", 2)).thenThrow(
            new DataTableException("The column does not exist", DataTableErrorType.COLUMN_NOT_FOUND));

        mockMvc.perform(get(URL))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("The column does not exist"))
            .andExpect(jsonPath("$.errorKey").value(105));
    }

    @Test
    void testGetFileTellsTheLengthOfTheFile() throws Exception {
        stubFile("cat.png", "image/png");

        mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(header().longValue("Content-Length", 3));
    }

    @Test
    void testGetFileSendsTheFileAlsoToAReaderWhoNamesItsTag() throws Exception {
        stubFile("cat.png", "image/png");

        mockMvc.perform(
            get(URL)
                .header("If-None-Match", "\"file-3\""))
            .andExpect(status().isOk())
            .andExpect(header().stringValues("ETag", "\"file-3\""))
            .andExpect(content().bytes(CONTENT));
    }

    @Test
    void testRefusalsStayTheSameForAReaderWhoNamesTheTag() throws Exception {
        when(workspaceDataTableFacade.getFileContent(5, 8, "photo", 2))
            .thenThrow(new AccessDeniedException("Access Denied"))
            .thenThrow(new NotFoundException("The file does not exist", WorkspaceDataTableErrorType.FILE_NOT_FOUND));

        for (int expectedStatus : new int[] {
            403, 404
        }) {
            mockMvc.perform(
                get(URL)
                    .header("If-None-Match", "\"file-3\""))
                .andExpect(status().is(expectedStatus))
                .andExpect(header().doesNotExist("ETag"));
        }
    }

    @Test
    @Timeout(60)
    void testReadKeepsItsPlaceUntilTheBytesAreWritten() throws Exception {
        stubFile("cat.png", "image/png");

        CountDownLatch writingLatch = new CountDownLatch(4);
        CountDownLatch finishLatch = new CountDownLatch(1);
        List<Future<ResultActions>> futures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(5)) {
            try {
                for (int index = 0; index < 4; index++) {
                    futures.add(
                        executorService.submit(
                            () -> getFileAs("user", new BlockingOutputStream(writingLatch, finishLatch))));
                }

                writingLatch.await();

                mockMvc.perform(
                    get(URL)
                        .header("If-None-Match", "\"file-3\""))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().doesNotExist("ETag"))
                    .andExpect(header().stringValues("Retry-After", "2"))
                    .andExpect(header().doesNotExist("Content-Disposition"))
                    .andExpect(jsonPath("$.detail").value("Too many files are being opened. Try again in a moment."))
                    .andExpect(jsonPath("$.entityClass").value("DataTableErrorType"))
                    .andExpect(jsonPath("$.errorKey").value(128));

                verify(workspaceDataTableFacade, times(4)).getFileContent(5, 8, "photo", 2);

                Future<ResultActions> otherPersonFuture = executorService.submit(
                    () -> getFileAs("ivo", new ByteArrayOutputStream()));

                ResultActions resultActions = otherPersonFuture.get();

                resultActions.andExpect(status().isOk());
            } finally {
                finishLatch.countDown();
            }

            for (Future<ResultActions> future : futures) {
                ResultActions futureResultActions = future.get();

                futureResultActions.andExpect(status().isOk());
            }
        }

        mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(content().bytes(CONTENT));
    }

    @Test
    @Timeout(60)
    void testPeopleWhoSignInThroughAProviderHavePlacesOfTheirOwn() throws Exception {
        stubFile("cat.png", "image/png");

        CountDownLatch writingLatch = new CountDownLatch(4);
        CountDownLatch finishLatch = new CountDownLatch(1);
        List<Future<ResultActions>> futures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(5)) {
            try {
                for (int index = 0; index < 4; index++) {
                    futures.add(
                        executorService.submit(
                            () -> getFileAs(
                                createProviderUser("ana"), new BlockingOutputStream(writingLatch, finishLatch))));
                }

                writingLatch.await();

                Future<ResultActions> ivoFuture = executorService.submit(
                    () -> getFileAs(createProviderUser("ivo"), new ByteArrayOutputStream()));

                ResultActions ivoResultActions = ivoFuture.get();

                ivoResultActions.andExpect(status().isOk());

                Future<ResultActions> anaFuture = executorService.submit(
                    () -> getFileAs(createProviderUser("ana"), new ByteArrayOutputStream()));

                ResultActions anaResultActions = anaFuture.get();

                anaResultActions.andExpect(status().isTooManyRequests());
            } finally {
                finishLatch.countDown();
            }

            for (Future<ResultActions> future : futures) {
                ResultActions resultActions = future.get();

                resultActions.andExpect(status().isOk());
            }
        }
    }

    @Test
    void testPlaceIsFreeAfterTheReaderHungUp() throws Exception {
        stubFile("cat.png", "image/png");

        for (int index = 0; index < 11; index++) {
            RecordingOutputStream outputStream = new RecordingOutputStream(() -> {
                throw new IOException("The reader hung up");
            });

            getFile(outputStream)
                .andExpect(status().isOk());

            assertThat(outputStream.toByteArray()).isEqualTo(CONTENT);
        }

        mockMvc.perform(get(URL))
            .andExpect(status().isOk());
    }

    @Test
    void testSlowReaderLosesItsPlaceAfterTwoMinutes() throws Exception {
        byte[] content = new byte[40_000];

        Arrays.fill(content, (byte) 7);

        stubFile("cat.png", "image/png", content);

        for (int index = 0; index < 11; index++) {
            try (RecordingOutputStream outputStream = new RecordingOutputStream(
                () -> testClock.advance(Duration.ofSeconds(61)))) {

                assertThatExceptionOfType(DataTableFileNotSentException.class)
                    .isThrownBy(() -> getFile(outputStream));

                assertThat(outputStream.toByteArray()).isEqualTo(Arrays.copyOf(content, 16_384));
            }
        }

        mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(content().bytes(content));
    }

    private static OAuth2User createProviderUser(String login) {
        return new DefaultOAuth2User(List.of(), Map.of("login", login), "login");
    }

    private ResultActions getFile(OutputStream outputStream) throws Exception {
        return mockMvc.perform(
            get(URL)
                .requestAttr(ResponseStreamFilter.OUTPUT_STREAM_ATTRIBUTE, outputStream));
    }

    private ResultActions getFileAs(Object principal, OutputStream outputStream) throws Exception {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken(principal, "", List.of()));

        SecurityContextHolder.setContext(securityContext);

        try {
            return getFile(outputStream);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private ContentDisposition getContentDisposition() throws Exception {
        MvcResult mvcResult = mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        List<String> values = response.getHeaders(HttpHeaders.CONTENT_DISPOSITION);

        assertThat(values).hasSize(1);
        assertThat(values.getFirst())
            .startsWith("attachment;")
            .matches("[\\x20-\\x7e]+");
        assertThat(response.getHeaderNames()).doesNotContain("X");

        return ContentDisposition.parse(values.getFirst());
    }

    private void stubFile(String name, String mimeType) {
        stubFile(name, mimeType, CONTENT);
    }

    private void stubFile(String name, String mimeType, byte[] content) {
        when(workspaceDataTableFacade.getFileContent(5, 8, "photo", 2)).thenReturn(
            new DataTableFileContent(new DataTableFileInfo(3, name, mimeType, content.length, false), content));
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

    private static final class RecordingOutputStream extends OutputStream {

        private final ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        private final WriteListener writeListener;

        private RecordingOutputStream(WriteListener writeListener) {
            this.writeListener = writeListener;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            byteArrayOutputStream.write(bytes, offset, length);

            writeListener.onWrite();
        }

        @Override
        public void write(int value) throws IOException {
            byteArrayOutputStream.write(value);

            writeListener.onWrite();
        }

        private byte[] toByteArray() {
            return byteArrayOutputStream.toByteArray();
        }
    }

    private interface WriteListener {

        void onWrite() throws IOException;
    }
}
