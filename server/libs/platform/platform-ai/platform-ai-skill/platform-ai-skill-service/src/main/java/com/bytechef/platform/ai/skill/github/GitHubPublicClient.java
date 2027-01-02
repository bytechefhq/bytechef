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

package com.bytechef.platform.ai.skill.github;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.PrivateAddressGuardedHttpClient;
import com.bytechef.platform.ai.skill.github.dto.GitHubResponse;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class GitHubPublicClient {

    private static final String API_HOST = "api.github.com";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_RESPONSE_SIZE = 20 * 1024 * 1024;
    private static final String RAW_HOST = "raw.githubusercontent.com";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final HttpClient httpClient;

    public GitHubPublicClient() {
        this(
            new PrivateAddressGuardedHttpClient(
                HttpClient.newBuilder()
                    .connectTimeout(CONNECT_TIMEOUT),
                Set.of()));
    }

    GitHubPublicClient(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    public GitHubResponse get(String path, Map<String, String> queryParameters) {
        HttpResponse<byte[]> httpResponse = send(API_HOST, path, queryParameters);

        Object body = httpResponse.statusCode() == 200
            ? JsonUtils.read(new String(httpResponse.body(), StandardCharsets.UTF_8)) : null;

        return new GitHubResponse(httpResponse.statusCode(), body);
    }

    public GitHubResponse getFile(GitHubLocation gitHubLocation, String commitSha, String path) {
        HttpResponse<byte[]> httpResponse = send(
            RAW_HOST, "/" + gitHubLocation.owner() + "/" + gitHubLocation.name() + "/" + commitSha + "/" + path,
            Map.of());

        return new GitHubResponse(httpResponse.statusCode(), httpResponse.body());
    }

    private HttpResponse<byte[]> send(String host, String path, Map<String, String> queryParameters) {
        HttpRequest httpRequest = HttpRequest.newBuilder(toUri(host, path, queryParameters))
            .header("User-Agent", "ByteChef")
            .timeout(REQUEST_TIMEOUT)
            .GET()
            .build();

        try {
            return httpClient.send(httpRequest, BodyHandlers.limiting(BodyHandlers.ofByteArray(), MAX_RESPONSE_SIZE));
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            throw new IllegalStateException("Interrupted while reading from GitHub", interruptedException);
        } catch (IOException ioException) {
            throw GitHubSkillReader.unreachable(ioException);
        }
    }

    private static @Nullable String toQuery(Map<String, String> queryParameters) {
        if (queryParameters.isEmpty()) {
            return null;
        }

        return queryParameters.entrySet()
            .stream()
            .map(entry -> entry.getKey() + "=" + entry.getValue())
            .collect(Collectors.joining("&"));
    }

    private static URI toUri(String host, String path, Map<String, String> queryParameters) {
        try {
            URI uri = new URI("https", host, path, toQuery(queryParameters), null);

            return URI.create(uri.toASCIIString());
        } catch (URISyntaxException uriSyntaxException) {
            throw new IllegalArgumentException("Invalid path: " + path, uriSyntaxException);
        }
    }
}
