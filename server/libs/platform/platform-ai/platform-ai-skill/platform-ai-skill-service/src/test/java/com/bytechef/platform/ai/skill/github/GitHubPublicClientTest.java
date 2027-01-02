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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.github.dto.GitHubResponse;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class GitHubPublicClientTest {

    private final HttpClient httpClient = mock(HttpClient.class);
    private final GitHubPublicClient gitHubPublicClient = new GitHubPublicClient(httpClient);

    @Test
    void testGet() throws Exception {
        mockResponse(200, "{\"sha\":\"abc\"}");

        assertThat(gitHubPublicClient.get("/repos/acme/skills/commits/feature/x", Map.of("per_page", "1")))
            .isEqualTo(new GitHubResponse(200, Map.of("sha", "abc")));
        assertThat(getRequestedUri())
            .isEqualTo(URI.create("https://api.github.com/repos/acme/skills/commits/feature/x?per_page=1"));
    }

    @Test
    void testGetDoesNotReadTheBodyOfAFailedRequest() throws Exception {
        mockResponse(404, "<html>");

        assertThat(gitHubPublicClient.get("/repos/acme/skills", Map.of())).isEqualTo(new GitHubResponse(404, null));
    }

    @Test
    void testGetFileEncodesThePath() throws Exception {
        mockResponse(200, "x");

        GitHubLocation gitHubLocation = new GitHubLocation("acme", "skills", "main", "");

        GitHubResponse gitHubResponse = gitHubPublicClient.getFile(gitHubLocation, "abc", "a b/what?#\u010d%2e.md");

        assertThat((byte[]) gitHubResponse.body()).isEqualTo("x".getBytes(StandardCharsets.UTF_8));
        assertThat(getRequestedUri())
            .isEqualTo(
                URI.create("https://raw.githubusercontent.com/acme/skills/abc/a%20b/what%3F%23%C4%8D%252e.md"));
    }

    @Test
    void testUnreachable() throws Exception {
        when(httpClient.send(any(), ArgumentMatchers.<BodyHandler<byte[]>>any())).thenThrow(new IOException("closed"));

        assertThatThrownBy(() -> gitHubPublicClient.get("/repos/acme/skills", Map.of()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("could not be reached");
    }

    private URI getRequestedUri() throws Exception {
        ArgumentCaptor<HttpRequest> argumentCaptor = ArgumentCaptor.forClass(HttpRequest.class);

        verify(httpClient).send(argumentCaptor.capture(), any());

        HttpRequest httpRequest = argumentCaptor.getValue();

        return httpRequest.uri();
    }

    @SuppressWarnings("unchecked")
    private void mockResponse(int statusCode, String body) throws Exception {
        HttpResponse<byte[]> httpResponse = mock(HttpResponse.class);

        when(httpResponse.body()).thenReturn(body.getBytes(StandardCharsets.UTF_8));
        when(httpResponse.statusCode()).thenReturn(statusCode);
        when(httpClient.send(any(), ArgumentMatchers.<BodyHandler<byte[]>>any())).thenReturn(httpResponse);
    }
}
