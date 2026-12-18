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

package com.bytechef.platform.ai.provider.ollama;

import com.bytechef.commons.util.JsonUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class OllamaModelClient {

    public static final String DEFAULT_URL = "http://localhost:11434";

    private static final Duration CACHE_TTL = Duration.ofSeconds(30);
    private static final String CAPABILITY_COMPLETION = "completion";
    private static final String CAPABILITY_EMBEDDING = "embedding";
    private static final String CAPABILITY_THINKING = "thinking";
    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private static final Logger log = LoggerFactory.getLogger(OllamaModelClient.class);

    private final Cache<String, List<OllamaModel>> modelsCache = Caffeine.newBuilder()
        .maximumSize(100)
        .expireAfterWrite(CACHE_TTL)
        .build();
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(TIMEOUT)
        .build();

    public List<String> getChatModels(@Nullable String url, @Nullable String apiKey) {
        return filterModelNames(getModels(url, apiKey), OllamaModelClient::isChatModel);
    }

    public List<String> getEmbeddingModels(@Nullable String url, @Nullable String apiKey) {
        return filterModelNames(getModels(url, apiKey), OllamaModelClient::isEmbeddingModel);
    }

    public List<String> getThinkingModels(@Nullable String url, @Nullable String apiKey) {
        return filterModelNames(getModels(url, apiKey), OllamaModelClient::isThinkingModel);
    }

    private List<OllamaModel> getModels(@Nullable String url, @Nullable String apiKey) {
        String baseUrl = normalizeUrl(url);
        String cacheKey = apiKey == null || apiKey.isBlank() ? baseUrl : baseUrl + "#" + apiKey;

        return modelsCache.get(cacheKey, key -> fetchModels(baseUrl, apiKey));
    }

    private List<OllamaModel> fetchModels(String baseUrl, @Nullable String apiKey) {
        HttpRequest.Builder httpRequestBuilder = HttpRequest.newBuilder(URI.create(baseUrl + "/api/tags"))
            .timeout(TIMEOUT)
            .GET();

        if (apiKey != null && !apiKey.isBlank()) {
            httpRequestBuilder.header("Authorization", "Bearer " + apiKey);
        }

        HttpRequest httpRequest = httpRequestBuilder.build();

        try {
            HttpResponse<String> httpResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (httpResponse.statusCode() != 200) {
                log.debug("Ollama server {} returned status {} for /api/tags", baseUrl, httpResponse.statusCode());

                return List.of();
            }

            return toOllamaModels(parseTagEntries(httpResponse.body()), baseUrl, apiKey);
        } catch (IOException | IllegalArgumentException exception) {
            log.debug("Unable to list the models of the Ollama server {}: {}", baseUrl, exception.getMessage());

            return List.of();
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            return List.of();
        }
    }

    private List<OllamaModel> toOllamaModels(List<TagEntry> tagEntries, String baseUrl, @Nullable String apiKey)
        throws InterruptedException {

        Map<String, CompletableFuture<List<String>>> capabilityFutures = new HashMap<>();

        for (TagEntry tagEntry : tagEntries) {
            if (tagEntry.capabilities() == null) {
                capabilityFutures.put(tagEntry.name(), fetchCapabilities(baseUrl, apiKey, tagEntry.name()));
            }
        }

        awaitCapabilities(capabilityFutures.values(), baseUrl);

        List<OllamaModel> models = new ArrayList<>();

        for (TagEntry tagEntry : tagEntries) {
            List<String> capabilities = tagEntry.capabilities();

            if (capabilities == null) {
                CompletableFuture<List<String>> capabilityFuture = capabilityFutures.get(tagEntry.name());

                capabilities = capabilityFuture.getNow(List.of());
            }

            models.add(new OllamaModel(tagEntry.name(), capabilities, tagEntry.remote()));
        }

        return models;
    }

    private static void awaitCapabilities(Collection<CompletableFuture<List<String>>> capabilityFutures, String baseUrl)
        throws InterruptedException {

        if (capabilityFutures.isEmpty()) {
            return;
        }

        CompletableFuture<Void> allCapabilitiesFuture = CompletableFuture.allOf(
            capabilityFutures.toArray(CompletableFuture[]::new));

        try {
            allCapabilitiesFuture.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException | TimeoutException exception) {
            log.debug("Not every model capability of the Ollama server {} arrived in time", baseUrl, exception);
        }
    }

    private CompletableFuture<List<String>> fetchCapabilities(
        String baseUrl, @Nullable String apiKey, String modelName) {

        HttpRequest.Builder httpRequestBuilder = HttpRequest.newBuilder(URI.create(baseUrl + "/api/show"))
            .timeout(TIMEOUT)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.write(Map.of("model", modelName))));

        if (apiKey != null && !apiKey.isBlank()) {
            httpRequestBuilder.header("Authorization", "Bearer " + apiKey);
        }

        HttpRequest httpRequest = httpRequestBuilder.build();

        return httpClient.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofString())
            .thenApply(httpResponse -> parseCapabilities(httpResponse, baseUrl, modelName))
            .exceptionally(throwable -> {
                log.debug(
                    "Unable to read the capabilities of {} from the Ollama server {}: {}", modelName, baseUrl,
                    throwable.getMessage());

                return List.of();
            });
    }

    @SuppressWarnings("unchecked")
    private static List<String> parseCapabilities(
        HttpResponse<String> httpResponse, String baseUrl, String modelName) {

        if (httpResponse.statusCode() != 200) {
            log.debug(
                "Ollama server {} returned status {} for /api/show of {}", baseUrl, httpResponse.statusCode(),
                modelName);

            return List.of();
        }

        Map<String, ?> modelInfo = JsonUtils.read(httpResponse.body(), Map.class);

        List<String> capabilities = toCapabilities(modelInfo.get("capabilities"));

        return capabilities == null ? List.of() : capabilities;
    }

    private static List<String> filterModelNames(List<OllamaModel> models, Predicate<OllamaModel> predicate) {
        return models.stream()
            .filter(predicate)
            .sorted(Comparator.comparing(OllamaModel::remote))
            .map(OllamaModel::name)
            .toList();
    }

    private static boolean isChatModel(OllamaModel model) {
        List<String> capabilities = model.capabilities();

        if (capabilities.isEmpty()) {
            return !isEmbeddingModelName(model.name());
        }

        return capabilities.contains(CAPABILITY_COMPLETION);
    }

    private static boolean isEmbeddingModel(OllamaModel model) {
        List<String> capabilities = model.capabilities();

        if (capabilities.isEmpty()) {
            return isEmbeddingModelName(model.name());
        }

        return capabilities.contains(CAPABILITY_EMBEDDING);
    }

    private static boolean isThinkingModel(OllamaModel model) {
        List<String> capabilities = model.capabilities();

        return capabilities.contains(CAPABILITY_THINKING);
    }

    private static boolean isEmbeddingModelName(String name) {
        return name.contains("embed");
    }

    private static String normalizeUrl(@Nullable String url) {
        if (url == null || url.isBlank()) {
            return DEFAULT_URL;
        }

        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    @SuppressWarnings("unchecked")
    private static List<TagEntry> parseTagEntries(String body) {
        Map<String, ?> tags = JsonUtils.read(body, Map.class);

        if (!(tags.get("models") instanceof Collection<?> modelEntries)) {
            return List.of();
        }

        List<TagEntry> tagEntries = new ArrayList<>();

        for (Object modelEntry : modelEntries) {
            if (!(modelEntry instanceof Map<?, ?> modelMap) || !(modelMap.get("name") instanceof String name)) {
                continue;
            }

            tagEntries.add(
                new TagEntry(name, toCapabilities(modelMap.get("capabilities")), modelMap.get("remote_host") != null));
        }

        return tagEntries;
    }

    private static @Nullable List<String> toCapabilities(@Nullable Object capabilities) {
        if (!(capabilities instanceof Collection<?> capabilityEntries)) {
            return null;
        }

        return capabilityEntries.stream()
            .map(String::valueOf)
            .toList();
    }

    private record OllamaModel(String name, List<String> capabilities, boolean remote) {
    }

    private record TagEntry(String name, @Nullable List<String> capabilities, boolean remote) {
    }
}
