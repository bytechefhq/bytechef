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

package com.bytechef.automation.configuration.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.dto.ConnectionWorkflowDTO;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.web.graphql.config.AutomationConfigurationGraphQlConfigurationSharedMocks;
import com.bytechef.automation.configuration.web.graphql.config.AutomationConfigurationGraphQlTestConfiguration;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.tag.domain.Tag;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    AutomationConfigurationGraphQlTestConfiguration.class,
    ConnectionGraphQlController.class
})
@GraphQlTest(
    controllers = ConnectionGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
@AutomationConfigurationGraphQlConfigurationSharedMocks
public class ConnectionGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    @Test
    void testDisconnectConnection() {
        // Given
        long connectionId = 123L;

        doNothing().when(workspaceConnectionFacade)
            .disconnectConnection(anyLong());

        // When & Then
        this.graphQlTester
            .document("""
                mutation {
                    disconnectConnection(connectionId: 123)
                }
                """)
            .execute()
            .path("disconnectConnection")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(workspaceConnectionFacade).disconnectConnection(connectionId);
    }

    @Test
    void testDisconnectConnectionWithVariable() {
        // Given
        long connectionId = 456L;

        doNothing().when(workspaceConnectionFacade)
            .disconnectConnection(anyLong());

        // When & Then
        this.graphQlTester
            .document("""
                mutation DisconnectConnection($connectionId: ID!) {
                    disconnectConnection(connectionId: $connectionId)
                }
                """)
            .variable("connectionId", connectionId)
            .execute()
            .path("disconnectConnection")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(workspaceConnectionFacade).disconnectConnection(connectionId);
    }

    @Test
    void testDisconnectConnectionFromWorkflow() {
        this.graphQlTester
            .document("""
                mutation {
                    disconnectConnectionFromWorkflow(connectionId: 321, id: 654, usage: EDITOR)
                }
                """)
            .execute()
            .path("disconnectConnectionFromWorkflow")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(workspaceConnectionFacade).disconnectConnection(321L, ConnectionWorkflowDTO.Usage.EDITOR, 654L);
    }

    @Test
    void testConnectionWorkflows() {
        when(workspaceConnectionFacade.getConnectionWorkflows(321L))
            .thenReturn(
                List.of(
                    new ConnectionWorkflowDTO(
                        7L, 11L, "CRM Sync", 3, ConnectionWorkflowDTO.Usage.DEPLOYMENT, "workflow-1", "Push contacts",
                        "uuid-1"),
                    new ConnectionWorkflowDTO(
                        8L, 11L, "CRM Sync", 4, ConnectionWorkflowDTO.Usage.EDITOR, "workflow-2", "Pull deals",
                        null)));

        this.graphQlTester
            .document("""
                query {
                    connectionWorkflows(connectionId: 321) {
                        id
                        projectId
                        projectName
                        projectVersion
                        usage
                        workflowId
                        workflowName
                        workflowUuid
                    }
                }
                """)
            .execute()
            .path("connectionWorkflows[0].id")
            .entity(String.class)
            .isEqualTo("7")
            .path("connectionWorkflows[0].projectId")
            .entity(String.class)
            .isEqualTo("11")
            .path("connectionWorkflows[0].projectName")
            .entity(String.class)
            .isEqualTo("CRM Sync")
            .path("connectionWorkflows[0].projectVersion")
            .entity(Integer.class)
            .isEqualTo(3)
            .path("connectionWorkflows[0].usage")
            .entity(String.class)
            .isEqualTo("DEPLOYMENT")
            .path("connectionWorkflows[0].workflowName")
            .entity(String.class)
            .isEqualTo("Push contacts")
            .path("connectionWorkflows[0].workflowUuid")
            .entity(String.class)
            .isEqualTo("uuid-1")
            .path("connectionWorkflows[1].usage")
            .entity(String.class)
            .isEqualTo("EDITOR")
            .path("connectionWorkflows[1].workflowUuid")
            .valueIsNull();
    }

    @Test
    void testUpdateConnectionCredentials() {
        doNothing().when(workspaceConnectionFacade)
            .updateConnectionCredentials(anyLong(), anyMap(), anyInt());

        this.graphQlTester
            .document("""
                mutation UpdateConnectionCredentials($input: UpdateConnectionCredentialsInput!) {
                    updateConnectionCredentials(input: $input)
                }
                """)
            .variable("input", Map.of("connectionId", 789, "parameters", Map.of("token", "new-token"), "version", 3))
            .execute()
            .path("updateConnectionCredentials")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(workspaceConnectionFacade).updateConnectionCredentials(789L, Map.of("token", "new-token"), 3);
    }

    @Test
    void testRegisterExistingConnectionMutation() {
        when(workspaceConnectionFacade.registerExisting(
            eq(1L), any(ConnectionDTO.class), eq(CredentialStoreType.HASHICORP_VAULT), anyString()))
                .thenReturn(42L);

        this.graphQlTester
            .document("""
                mutation {
                    registerExistingConnection(input: {
                        componentName: "acme-api"
                        connectionVersion: 1
                        credentialRef: "secret/data/bytechef/connections/abc-uuid"
                        credentialStoreType: HASHICORP_VAULT
                        environmentId: "1"
                        name: "vault-backed conn"
                        tags: [{id: "7", name: "existing"}, {name: "fresh"}]
                        workspaceId: "1"
                    })
                }
                """)
            .execute()
            .path("registerExistingConnection")
            .entity(Long.class)
            .isEqualTo(42L);

        ArgumentCaptor<ConnectionDTO> connectionDTOCaptor = ArgumentCaptor.forClass(ConnectionDTO.class);

        verify(workspaceConnectionFacade).registerExisting(
            eq(1L), connectionDTOCaptor.capture(), eq(CredentialStoreType.HASHICORP_VAULT),
            eq("secret/data/bytechef/connections/abc-uuid"));

        ConnectionDTO connectionDTO = connectionDTOCaptor.getValue();

        assertThat(connectionDTO.tags())
            .extracting(Tag::getId, Tag::getName)
            .containsExactly(tuple(7L, "existing"), tuple(null, "fresh"));
    }
}
