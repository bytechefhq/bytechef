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

import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.exception.AiSkillErrorType;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class GitHubConnectionFacade {

    private static final String CUSTOM_ACTION = "customAction";
    private static final String GITHUB = "github";

    private final ObjectProvider<ActionDefinitionFacade> actionDefinitionFacadeProvider;
    private final ObjectProvider<ConnectionService> connectionServiceProvider;

    GitHubConnectionFacade(
        ObjectProvider<ActionDefinitionFacade> actionDefinitionFacadeProvider,
        ObjectProvider<ConnectionService> connectionServiceProvider) {

        this.actionDefinitionFacadeProvider = actionDefinitionFacadeProvider;
        this.connectionServiceProvider = connectionServiceProvider;
    }

    @PreAuthorize("hasPermission(#connectionId, 'Connection', 'WORKFLOW_VIEW')")
    public Response get(long connectionId, String path, Map<String, String> queryParameters) {
        ConnectionService connectionService = connectionServiceProvider.getObject();

        Connection connection = connectionService.fetchConnection(connectionId)
            .filter(curConnection -> GITHUB.equals(curConnection.getComponentName()))
            .orElseThrow(
                () -> new ConfigurationException(
                    "The GitHub connection no longer exists. Choose another one.", AiSkillErrorType.IMPORT_SKILL));

        ActionDefinitionFacade actionDefinitionFacade = actionDefinitionFacadeProvider.getObject();

        Object result = actionDefinitionFacade.executePerform(
            GITHUB, connection.getConnectionVersion(), CUSTOM_ACTION, null, null, null, null, null,
            Map.of("method", "GET", "path", path, "queryParameters", queryParameters),
            Map.of(GITHUB, connectionId), Map.of(), null, null, false, null, null, null);

        if (result instanceof Response response) {
            return response;
        }

        throw new IllegalStateException("Unexpected response of the GitHub component");
    }
}
