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

package com.bytechef.automation.assetfile.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CreateAssetFileFromUrlToolCallbackTest {

    private static final Set<String> ALLOWED_TEST_HOSTS = Set.of("files.example.com");

    private final AssetFileFacade assetFileFacade = mock(AssetFileFacade.class);

    @Test
    void testGetToolDefinitionName() {
        CreateAssetFileFromUrlToolCallback toolCallback =
            new CreateAssetFileFromUrlToolCallback(assetFileFacade, null);

        assertThat(toolCallback.getToolDefinition()
            .name()).isEqualTo("createAssetFileFromUrl");
    }

    @Test
    void testCallRejectsPrivateAddress() throws Exception {
        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(
            stubResponse(200, "text/plain", "secret".getBytes(StandardCharsets.UTF_8)), 64 * 1024 * 1024);

        String result = toolCallback.call(
            "{\"url\":\"http://127.0.0.1:8080/admin\"}", workspaceToolContext());

        assertThat(result).contains(CreateAssetFileFromUrlToolCallback.REFUSED_URL_MESSAGE)
            .doesNotContainIgnoringCase("loopback");

        verify(assetFileFacade, never()).createFromAi(
            anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void testProductionConstructorRejectsPrivateAddress() {
        CreateAssetFileFromUrlToolCallback toolCallback =
            new CreateAssetFileFromUrlToolCallback(assetFileFacade, null);

        String result = toolCallback.call(
            "{\"url\":\"http://127.0.0.1:8080/admin\"}", workspaceToolContext());

        assertThat(result).contains(CreateAssetFileFromUrlToolCallback.REFUSED_URL_MESSAGE)
            .doesNotContainIgnoringCase("loopback");

        verify(assetFileFacade, never()).createFromAi(
            anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void testCallChecksWorkspaceContextBeforeUrlValidation() throws Exception {
        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(
            stubResponse(200, "text/plain", "secret".getBytes(StandardCharsets.UTF_8)), 64 * 1024 * 1024);

        String result = toolCallback.call(
            "{\"url\":\"http://127.0.0.1:8080/admin\"}", new ToolContext(Map.of()));

        assertThat(result).contains("Workspace context unavailable");
    }

    @Test
    void testResolveMaxDownloadBytesUsesFacadeQuotaWhenSmallerThanCeiling() {
        AssetFileFacade smallQuotaFacade = mock(AssetFileFacade.class);

        when(smallQuotaFacade.getMaxFileSizeBytes()).thenReturn(1024L);

        assertThat(CreateAssetFileFromUrlToolCallback.resolveMaxDownloadBytes(smallQuotaFacade)).isEqualTo(1024);
    }

    @Test
    void testResolveMaxDownloadBytesFallsBackToCeilingWhenQuotaIsUnlimited() {
        AssetFileFacade unlimitedQuotaFacade = mock(AssetFileFacade.class);

        when(unlimitedQuotaFacade.getMaxFileSizeBytes()).thenReturn(-1L);

        assertThat(CreateAssetFileFromUrlToolCallback.resolveMaxDownloadBytes(unlimitedQuotaFacade))
            .isEqualTo(CreateAssetFileFromUrlToolCallback.MAX_DOWNLOAD_BYTES);
    }

    @Test
    void testResolveMaxDownloadBytesFallsBackToCeilingWhenQuotaExceedsIt() {
        AssetFileFacade largeQuotaFacade = mock(AssetFileFacade.class);

        when(largeQuotaFacade.getMaxFileSizeBytes()).thenReturn(Long.MAX_VALUE);

        assertThat(CreateAssetFileFromUrlToolCallback.resolveMaxDownloadBytes(largeQuotaFacade))
            .isEqualTo(CreateAssetFileFromUrlToolCallback.MAX_DOWNLOAD_BYTES);
    }

    @Test
    void testDefaultHttpClientNeverFollowsRedirects() {
        HttpClient httpClient = CreateAssetFileFromUrlToolCallback.createDefaultHttpClient();

        assertThat(httpClient.followRedirects()).isEqualTo(HttpClient.Redirect.NEVER);
    }

    @Test
    void testCallRejectsUnsupportedMimeType() throws Exception {
        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(
            stubResponse(200, "application/x-msdownload", new byte[] {
                4
            }), 64 * 1024 * 1024);

        String result = toolCallback.call(
            "{\"url\":\"https://files.example.com/setup.exe\"}", workspaceToolContext());

        assertThat(result).contains("Unsupported mime type");
    }

    @Test
    void testCallRejectsOversizePayload() throws Exception {
        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(
            stubResponse(200, "text/plain", "abcdefghij".getBytes(StandardCharsets.UTF_8)), 4);

        String result = toolCallback.call(
            "{\"url\":\"https://files.example.com/big.txt\"}", workspaceToolContext());

        assertThat(result).contains("exceeds");
    }

    @Test
    void testCallRejectsInvalidUtf8DeclaredAsText() throws Exception {
        byte[] invalidUtf8 = {
            (byte) 0xFF, (byte) 0xFE, 0x00
        };

        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(
            stubResponse(200, "text/plain", invalidUtf8), 64 * 1024 * 1024);

        String result = toolCallback.call(
            "{\"url\":\"https://files.example.com/bad.txt\"}", workspaceToolContext());

        assertThat(result).contains("not valid UTF-8");

        verify(assetFileFacade, never()).createFromAi(
            anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testCallRejectsSlowDripPastReadDeadline() throws Exception {
        HttpResponse<InputStream> response = mock(HttpResponse.class);

        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(new SlowInputStream("partial".getBytes(StandardCharsets.UTF_8), 200));
        when(response.headers()).thenReturn(
            HttpHeaders.of(Map.of("content-type", List.of("text/plain")), (name, value) -> true));

        HttpClient httpClient = mock(HttpClient.class);

        when(httpClient.send(any(), any(HttpResponse.BodyHandler.class))).thenReturn((HttpResponse) response);

        CreateAssetFileFromUrlToolCallback toolCallback = new CreateAssetFileFromUrlToolCallback(
            assetFileFacade, null, httpClient, 64 * 1024 * 1024, ALLOWED_TEST_HOSTS, Duration.ofMillis(10));

        String result = toolCallback.call(
            "{\"url\":\"https://files.example.com/slow.txt\"}", workspaceToolContext());

        assertThat(result).contains("10ms read deadline");

        verify(assetFileFacade, never()).createFromAi(
            anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    @Timeout(10)
    void testCallClosesStalledBodyThatThrowsOnCloseAtReadDeadline() throws Exception {
        assertStalledBodyIsRejected(new StalledInputStream(true));
    }

    @Test
    @Timeout(10)
    void testCallClosesStalledBodyThatEndsOnCloseAtReadDeadline() throws Exception {
        assertStalledBodyIsRejected(new StalledInputStream(false));
    }

    @Test
    void testCallRejectsRedirect() throws Exception {
        HttpResponse<InputStream> response = stubResponse(302, "text/plain", new byte[0]);

        when(response.headers()).thenReturn(
            HttpHeaders.of(Map.of("location", List.of("https://elsewhere.example.com/x")), (name, value) -> true));

        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(response, 64 * 1024 * 1024);

        String result = toolCallback.call(
            "{\"url\":\"https://files.example.com/moved\"}", workspaceToolContext());

        assertThat(result).contains("redirect");
    }

    @Test
    void testCallWithoutWorkspaceContextReturnsError() throws Exception {
        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(
            stubResponse(200, "text/plain", "hello".getBytes(StandardCharsets.UTF_8)), 64 * 1024 * 1024);

        String result = toolCallback.call(
            "{\"url\":\"https://files.example.com/a.txt\"}", new ToolContext(Map.of()));

        assertThat(result).contains("Workspace context unavailable");
    }

    @SuppressWarnings("unchecked")
    private void assertStalledBodyIsRejected(StalledInputStream stalledInputStream) throws Exception {
        HttpResponse<InputStream> response = mock(HttpResponse.class);

        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(stalledInputStream);
        when(response.headers()).thenReturn(
            HttpHeaders.of(Map.of("content-type", List.of("text/plain")), (name, value) -> true));

        HttpClient httpClient = mock(HttpClient.class);

        when(httpClient.send(any(), any(HttpResponse.BodyHandler.class))).thenReturn((HttpResponse) response);

        CreateAssetFileFromUrlToolCallback toolCallback = new CreateAssetFileFromUrlToolCallback(
            assetFileFacade, null, httpClient, 64 * 1024 * 1024, ALLOWED_TEST_HOSTS, Duration.ofMillis(50));

        String result = toolCallback.call(
            "{\"url\":\"https://files.example.com/stalled.txt\"}", workspaceToolContext());

        assertThat(result).contains("50ms read deadline");
        assertThat(stalledInputStream.closed).isTrue();

        verify(assetFileFacade, never()).createFromAi(
            anyLong(), anyInt(), any(), any(), any());
    }

    @SuppressWarnings("unchecked")
    private CreateAssetFileFromUrlToolCallback createToolCallback(
        HttpResponse<InputStream> response, int maxDownloadBytes) throws Exception {

        HttpClient httpClient = mock(HttpClient.class);

        when(httpClient.send(any(), any(HttpResponse.BodyHandler.class))).thenReturn((HttpResponse) response);

        return new CreateAssetFileFromUrlToolCallback(
            assetFileFacade, null, httpClient, maxDownloadBytes, ALLOWED_TEST_HOSTS);
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<InputStream> stubResponse(int statusCode, String contentType, byte[] body)
        throws IOException {

        HttpResponse<InputStream> response = mock(HttpResponse.class);

        when(response.statusCode()).thenReturn(statusCode);
        when(response.body()).thenReturn(new ByteArrayInputStream(body));
        when(response.headers()).thenReturn(
            HttpHeaders.of(Map.of("content-type", List.of(contentType)), (name, value) -> true));

        return response;
    }

    private ToolContext workspaceToolContext() {
        return new ToolContext(
            Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 1L));
    }

    private static final class StalledInputStream extends InputStream {

        private final CountDownLatch closeLatch = new CountDownLatch(1);
        private final boolean throwOnClose;
        private boolean served;
        private volatile boolean closed;

        private StalledInputStream(boolean throwOnClose) {
            this.throwOnClose = throwOnClose;
        }

        @Override
        public int read(byte[] destination, int offset, int length) throws IOException {
            if (!served) {
                served = true;
                destination[offset] = 'a';

                return 1;
            }

            try {
                closeLatch.await();
            } catch (InterruptedException exception) {
                Thread.currentThread()
                    .interrupt();

                throw new IOException("Interrupted while simulating a stalled response", exception);
            }

            if (throwOnClose) {
                throw new IOException("closed");
            }

            return -1;
        }

        @Override
        public int read() {
            throw new UnsupportedOperationException("readBounded() always reads via the byte[] overload");
        }

        @Override
        public void close() {
            closed = true;

            closeLatch.countDown();
        }
    }

    private static final class SlowInputStream extends InputStream {

        private final byte[] data;
        private final long sleepMillis;
        private boolean served;

        private SlowInputStream(byte[] data, long sleepMillis) {
            this.data = data;
            this.sleepMillis = sleepMillis;
        }

        @Override
        public int read(byte[] destination, int offset, int length) throws IOException {
            if (served) {
                return -1;
            }

            served = true;

            try {
                Thread.sleep(sleepMillis);
            } catch (InterruptedException exception) {
                Thread.currentThread()
                    .interrupt();

                throw new IOException("Interrupted while simulating a slow response", exception);
            }

            int copyLength = Math.min(length, data.length);

            System.arraycopy(data, 0, destination, offset, copyLength);

            return copyLength;
        }

        @Override
        public int read() {
            throw new UnsupportedOperationException("readBounded() always reads via the byte[] overload");
        }
    }
}
