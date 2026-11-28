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

package com.bytechef.platform.githubproxy.client.config;

import com.bytechef.platform.githubproxy.client.GitHubProxyClient;
import com.bytechef.platform.githubproxy.client.McpServerCatalogProxyClient;
import com.bytechef.platform.githubproxy.client.OAuthAppProxyClient;
import com.bytechef.platform.githubproxy.client.WorkflowTemplateProxyClient;
import com.bytechef.platform.githubproxy.client.internal.RestGitHubProxyClient;
import com.bytechef.platform.githubproxy.client.internal.RestMcpServerCatalogProxyClient;
import com.bytechef.platform.githubproxy.client.internal.RestOAuthAppProxyClient;
import com.bytechef.platform.githubproxy.client.internal.RestWorkflowTemplateProxyClient;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(GitHubProxyClientProperties.class)
class GitHubProxyClientConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "bytechef.workflow-templates", name = "enabled", matchIfMissing = true)
    GitHubProxyClient gitHubProxyClient(GitHubProxyClientProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

        RestClient restClient = getRestClient(properties, httpClient);

        return new RestGitHubProxyClient(restClient);
    }

    @Bean
    @ConditionalOnProperty(prefix = "bytechef.mcp-server-catalog", name = "enabled", matchIfMissing = true)
    McpServerCatalogProxyClient mcpServerCatalogProxyClient(GitHubProxyClientProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);

        requestFactory.setReadTimeout(Duration.ofSeconds(10));

        RestClient restClient = RestClient.builder()
            .baseUrl(properties.getBaseUrl())
            .requestFactory(requestFactory)
            .build();

        return new RestMcpServerCatalogProxyClient(restClient);
    }

    @Bean
    @ConditionalOnProperty(prefix = "bytechef.workflow-templates", name = "enabled", matchIfMissing = true)
    WorkflowTemplateProxyClient workflowTemplateProxyClient(GitHubProxyClientProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

        RestClient restClient = getRestClient(properties, httpClient);

        return new RestWorkflowTemplateProxyClient(restClient);
    }

    @Bean
    @Conditional(OAuthAppsApiKeyPresentCondition.class)
    OAuthAppProxyClient oAuthAppProxyClient(GitHubProxyClientProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);

        requestFactory.setReadTimeout(Duration.ofSeconds(10));

        GitHubProxyClientProperties.OauthApps oauthApps = properties.getOauthApps();

        RestClient restClient = RestClient.builder()
            .baseUrl(properties.getBaseUrl())
            .requestFactory(requestFactory)
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + oauthApps.getApiKey())
            .build();

        return new RestOAuthAppProxyClient(restClient);
    }

    private static RestClient getRestClient(GitHubProxyClientProperties properties, HttpClient httpClient) {
        return RestClient.builder()
            .baseUrl(properties.getBaseUrl())
            .requestFactory(new JdkClientHttpRequestFactory(httpClient))
            .build();
    }
}
