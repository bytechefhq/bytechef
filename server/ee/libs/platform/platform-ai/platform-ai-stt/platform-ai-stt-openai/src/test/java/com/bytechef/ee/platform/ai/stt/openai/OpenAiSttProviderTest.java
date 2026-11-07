/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.stt.SttProvider.TranscribeRequest;
import com.bytechef.ee.platform.ai.stt.SttProvider.TranscriptResult;
import com.bytechef.ee.platform.ai.stt.openai.config.OpenAiSttProviderConfiguration;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ExecutionException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import okhttp3.HttpUrl;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okio.Buffer;
import okio.ByteString;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OpenAiSttProviderTest {

    private static final byte[] AUDIO = {
        1, 2, 3, 4
    };

    private MockWebServer mockWebServer;

    @BeforeEach
    void setUp() throws Exception {
        mockWebServer = new MockWebServer();

        mockWebServer.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        mockWebServer.shutdown();
    }

    @Test
    void testTranscribePostsMultipartAndParsesResponse() throws InterruptedException, IOException {
        mockWebServer.enqueue(new MockResponse()
            .setHeader("Content-Type", "application/json")
            .setBody("{\"text\":\"hello world\",\"language\":\"english\",\"duration\":1.234}"));

        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.getAi()
            .getStt()
            .getOpenAi()
            .getOptions()
            .setModel("gpt-4o-mini-transcribe");

        OpenAiSttProvider provider = new OpenAiSttProvider(
            RestClient.builder()
                .baseUrl(mockWebServer.url("/")
                    .toString())
                .build(),
            applicationProperties);

        TranscriptResult result = provider.transcribe(new TranscribeRequest(
            new ByteArrayInputStream(new byte[] {
                1, 2, 3, 4
            }),
            "audio/webm", "en",
            Map.of("apiKey", "sk-test")));

        assertThat(result.text()).isEqualTo("hello world");
        assertThat(result.durationMs()).isEqualTo(1234L);
        assertThat(result.detectedLocale()).isEqualTo("english");

        RecordedRequest recorded = mockWebServer.takeRequest();

        assertThat(recorded.getMethod()).isEqualTo("POST");
        assertThat(recorded.getPath()).isEqualTo("/v1/audio/transcriptions");
        assertThat(recorded.getHeader("Authorization")).isEqualTo("Bearer sk-test");
        assertThat(recorded.getHeader("Content-Type")).startsWith("multipart/form-data");

        Buffer recordedBody = recorded.getBody();

        assertThat(recordedBody.indexOf(ByteString.of(AUDIO))).isPositive();
        assertThat(recordedBody.readUtf8())
            .contains("name=\"file\"", "name=\"model\"", "gpt-4o-mini-transcribe", "name=\"language\"");
    }

    @Test
    void testTranscribeThroughTheConfiguredRestClient() throws InterruptedException {
        mockWebServer.enqueue(new MockResponse()
            .setHeader("Content-Type", "application/json")
            .setBody("{\"text\":\"hello\"}"));

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Stt stt = ai.getStt();

        ApplicationProperties.Ai.Stt.OpenAi openAi = stt.getOpenAi();

        HttpUrl httpUrl = mockWebServer.url("");

        openAi.setBaseUrl(httpUrl.toString());

        new ApplicationContextRunner()
            .withBean(ApplicationProperties.class, () -> applicationProperties)
            .withUserConfiguration(OpenAiSttProviderConfiguration.class)
            .run(context -> {
                OpenAiSttProvider provider = new OpenAiSttProvider(
                    context.getBean(RestClient.class), applicationProperties);

                TranscriptResult result = provider.transcribe(createRequest("audio/mp4"));

                assertThat(result.text()).isEqualTo("hello");
            });

        RecordedRequest recorded = mockWebServer.takeRequest();

        Buffer recordedBody = recorded.getBody();

        assertThat(recordedBody.readUtf8()).contains("filename=\"audio.mp4\"");
    }

    @ParameterizedTest
    @CsvSource({
        "401,101", "403,101", "429,102", "400,103", "500,103"
    })
    void testTranscribeReportsAnOpenAiErrorWithoutItsResponse(int status, int errorKey) {
        mockWebServer.enqueue(new MockResponse()
            .setResponseCode(status)
            .setHeader("Content-Type", "application/json")
            .setBody("{\"error\":{\"message\":\"Incorrect API key provided: sk-te**st\"}}"));

        OpenAiSttProvider provider = createProvider();

        assertThatExceptionOfType(AbstractException.class)
            .isThrownBy(() -> provider.transcribe(createRequest("audio/webm")))
            .withNoCause()
            .satisfies(exception -> {
                assertThat(exception.getErrorKey()).isEqualTo(errorKey);
                assertThat(exception.getMessage()).doesNotContain("sk-te");
            });
    }

    @Test
    void testTranscribeFailsWhenTheResponseHasNoText() {
        mockWebServer.enqueue(new MockResponse()
            .setHeader("Content-Type", "application/json")
            .setBody("{}"));

        OpenAiSttProvider provider = createProvider();

        assertThatExceptionOfType(ExecutionException.class)
            .isThrownBy(() -> provider.transcribe(createRequest("audio/webm")));
    }

    @Test
    void testTranscribeFailsWhenOpenAiCannotBeReached() throws IOException {
        OpenAiSttProvider provider = createProvider();

        mockWebServer.shutdown();

        assertThatExceptionOfType(ExecutionException.class)
            .isThrownBy(() -> provider.transcribe(createRequest("audio/webm")))
            .withNoCause();
    }

    @Test
    void testTranscribeStripsMimeTypeParametersFromFilename() throws InterruptedException {
        RecordedRequest recorded = transcribeWithMimeType("Audio/WebM;codecs=opus");

        assertThat(recorded.getBody()
            .readUtf8()).contains("filename=\"audio.webm\"");
    }

    @Test
    void testTranscribeFallsBackToBinFilenameWhenMimeTypeIsNull() throws InterruptedException {
        RecordedRequest recorded = transcribeWithMimeType(null);

        assertThat(recorded.getBody()
            .readUtf8()).contains("filename=\"audio.bin\"")
                .doesNotContain("name=\"language\"");
    }

    @Test
    void testGetKeyReturnsExpected() {
        OpenAiSttProvider provider = new OpenAiSttProvider(
            RestClient.builder()
                .build(),
            new ApplicationProperties());

        assertThat(provider.getKey()).isEqualTo("openai");
    }

    private OpenAiSttProvider createProvider() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.getAi()
            .getStt()
            .getOpenAi()
            .getOptions()
            .setModel("gpt-4o-mini-transcribe");

        return new OpenAiSttProvider(
            RestClient.builder()
                .baseUrl(mockWebServer.url("/")
                    .toString())
                .build(),
            applicationProperties);
    }

    private static TranscribeRequest createRequest(@Nullable String mimeType) {
        return new TranscribeRequest(
            new ByteArrayInputStream(AUDIO), mimeType, null, Map.of("apiKey", "sk-test"));
    }

    private RecordedRequest transcribeWithMimeType(@Nullable String mimeType) throws InterruptedException {
        mockWebServer.enqueue(new MockResponse()
            .setHeader("Content-Type", "application/json")
            .setBody("{\"text\":\"hello\"}"));

        OpenAiSttProvider provider = createProvider();

        provider.transcribe(createRequest(mimeType));

        return mockWebServer.takeRequest();
    }
}
