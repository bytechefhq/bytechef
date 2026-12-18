/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.openai;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.stt.SttProvider;
import com.bytechef.ee.platform.ai.stt.exception.SttErrorType;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.util.Locale;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnProperty(prefix = "bytechef.ai.stt", name = "provider", havingValue = "openai", matchIfMissing = true)
public class OpenAiSttProvider implements SttProvider {

    public static final String KEY = "openai";

    private static final Logger log = LoggerFactory.getLogger(OpenAiSttProvider.class);

    private static final String TRANSCRIPTION_FAILED_MESSAGE = "OpenAI could not transcribe the recording.";

    private final RestClient restClient;

    private final String model;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public OpenAiSttProvider(RestClient openAiSttRestClient, ApplicationProperties applicationProperties) {
        this.restClient = openAiSttRestClient;
        this.model = applicationProperties.getAi()
            .getStt()
            .getOpenAi()
            .getOptions()
            .getModel();
    }

    @Override
    public String getKey() {
        return KEY;
    }

    @Override
    public TranscriptResult transcribe(TranscribeRequest request) {
        String apiKey = (String) request.connectionParameters()
            .getOrDefault("apiKey", "");

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();

        body.add("file", new InputStreamResource(request.audio()) {
            @Override
            public String getFilename() {
                return "audio." + extension(request.mimeType());
            }

            @Override
            public long contentLength() throws IOException {
                return -1;
            }
        });
        body.add("model", model);

        if (StringUtils.isNotBlank(request.locale())) {
            body.add("language", request.locale());
        }

        OpenAiResponse response = post(apiKey, body);

        if (response == null || response.text == null) {
            throw new ExecutionException(TRANSCRIPTION_FAILED_MESSAGE, SttErrorType.TRANSCRIPTION_FAILED);
        }

        long durationMs = response.duration == null ? 0L : Math.round(response.duration * 1000);

        return new TranscriptResult(response.text, durationMs, response.language);
    }

    private @Nullable OpenAiResponse post(String apiKey, MultiValueMap<String, Object> body) {
        try {
            return restClient.post()
                .uri("/v1/audio/transcriptions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(OpenAiResponse.class);
        } catch (RestClientResponseException exception) {
            log.error("OpenAI refused the transcription request", exception);

            HttpStatusCode statusCode = exception.getStatusCode();

            throw toException(statusCode.value());
        } catch (RestClientException exception) {
            log.error("The transcription request to OpenAI failed", exception);

            throw new ExecutionException(
                "OpenAI could not be reached or did not answer in time. Try again.",
                SttErrorType.TRANSCRIPTION_FAILED);
        }
    }

    private static AbstractException toException(int statusCode) {
        return switch (statusCode) {
            case 401, 403 -> new ConfigurationException(
                "OpenAI rejected the API key. Check the OpenAI provider on the AI Providers page.",
                SttErrorType.API_KEY_REJECTED);
            case 429 -> new ExecutionException(
                "The OpenAI rate limit or quota is exceeded. Try again later.", SttErrorType.RATE_LIMIT_EXCEEDED);
            default -> new ExecutionException(TRANSCRIPTION_FAILED_MESSAGE, SttErrorType.TRANSCRIPTION_FAILED);
        };
    }

    private static String extension(@Nullable String mimeType) {
        if (mimeType == null) {
            return "bin";
        }

        String baseType = StringUtils.substringBefore(mimeType, ';');

        baseType = StringUtils.lowerCase(baseType.strip(), Locale.ROOT);

        return switch (baseType) {
            case "audio/webm" -> "webm";
            case "audio/mp4" -> "mp4";
            case "audio/wav" -> "wav";
            case "audio/mpeg" -> "mp3";
            case "audio/ogg" -> "ogg";
            default -> "bin";
        };
    }

    @SuppressWarnings("PMD")
    private static final class OpenAiResponse {
        public String text;
        public String language;
        public Double duration;
    }
}
