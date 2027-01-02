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

package com.bytechef.platform.ai.skill.github.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.github.dto.GitHubResponse;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.OngoingStubbing;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @author Ivica Cardic
 */
class GitHubConnectionFacadeTest {

    private final ActionDefinitionFacade actionDefinitionFacade = mock(ActionDefinitionFacade.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private GitHubConnectionFacade gitHubConnectionFacade;

    @BeforeEach
    void beforeEach() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("actionDefinitionFacade", actionDefinitionFacade);
        beanFactory.addBean("connectionService", connectionService);

        gitHubConnectionFacade = new GitHubConnectionFacade(
            beanFactory.getBeanProvider(ActionDefinitionFacade.class),
            beanFactory.getBeanProvider(ConnectionService.class));
    }

    @Test
    void testGetUsesTheConnection() {
        mockConnection("github");

        Response response = mock(Response.class);

        when(response.getBody()).thenReturn(Map.of("sha", "abc"));
        when(response.getStatusCode()).thenReturn(200);

        whenPerformed().thenReturn(response);

        assertThat(gitHubConnectionFacade.get(7, "/repos/a/b", Map.of("recursive", "1")))
            .isEqualTo(new GitHubResponse(200, Map.of("sha", "abc")));
    }

    @Test
    void testGetReadsTheResponseOfARemoteWorker() {
        mockConnection("github");

        whenPerformed().thenReturn(Map.of("headers", Map.of(), "statusCode", 200, "body", Map.of("sha", "abc")));

        assertThat(gitHubConnectionFacade.get(7, "/repos/a/b", Map.of("recursive", "1")))
            .isEqualTo(new GitHubResponse(200, Map.of("sha", "abc")));
    }

    @Test
    void testGetReturnsTheStatusOfAFailedRequest() {
        mockConnection("github");

        whenPerformed().thenThrow(new IllegalStateException(new ProviderException(404, "Not Found")));

        assertThat(gitHubConnectionFacade.get(7, "/repos/a/b", Map.of("recursive", "1")))
            .isEqualTo(new GitHubResponse(404, null));
    }

    @Test
    void testGetKeepsOtherFailures() {
        mockConnection("github");

        IllegalStateException exception = new IllegalStateException("failed");

        whenPerformed().thenThrow(exception);

        assertThatThrownBy(() -> gitHubConnectionFacade.get(7, "/repos/a/b", Map.of("recursive", "1")))
            .isSameAs(exception);
    }

    @Test
    void testGetRefusesAConnectionOfAnotherComponent() {
        mockConnection("slack");

        assertThatThrownBy(() -> gitHubConnectionFacade.get(7, "/repos/a/b", Map.of()))
            .isInstanceOf(ConfigurationException.class);

        verifyNoInteractions(actionDefinitionFacade);
    }

    @Test
    void testGetChecksTheRightToUseTheConnection() throws NoSuchMethodException {
        Method method = GitHubConnectionFacade.class.getMethod("get", long.class, String.class, Map.class);

        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertThat(preAuthorize.value()).isEqualTo("hasPermission(#connectionId, 'Connection', 'WORKFLOW_EDIT')");
    }

    private void mockConnection(String componentName) {
        Connection connection = mock(Connection.class);

        when(connection.getComponentName()).thenReturn(componentName);
        when(connection.getConnectionVersion()).thenReturn(1);
        when(connectionService.fetchConnection(7)).thenReturn(Optional.of(connection));
    }

    private OngoingStubbing<Object> whenPerformed() {
        return when(
            actionDefinitionFacade.executePerform(
                eq("github"), eq(1), eq("customAction"), any(), any(), any(), any(), any(),
                eq(Map.of("method", "GET", "path", "/repos/a/b", "queryParameters", Map.of("recursive", "1"))),
                eq(Map.of("github", 7L)), any(), any(), any(), anyBoolean(), any(), any(), any()));
    }
}
