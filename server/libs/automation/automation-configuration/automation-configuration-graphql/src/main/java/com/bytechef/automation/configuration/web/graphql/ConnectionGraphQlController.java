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

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.dto.ConnectionWorkflowDTO;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.tag.domain.Tag;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnCoordinator
public class ConnectionGraphQlController {

    private final WorkspaceConnectionFacade workspaceConnectionFacade;

    @SuppressFBWarnings("EI")
    public ConnectionGraphQlController(WorkspaceConnectionFacade workspaceConnectionFacade) {
        this.workspaceConnectionFacade = workspaceConnectionFacade;
    }

    @MutationMapping(name = "disconnectConnection")
    public Boolean disconnectConnection(@Argument long connectionId) {
        workspaceConnectionFacade.disconnectConnection(connectionId);

        return true;
    }

    @MutationMapping(name = "disconnectConnectionFromWorkflow")
    public Boolean disconnectConnectionFromWorkflow(
        @Argument long connectionId, @Argument long id, @Argument ConnectionWorkflowDTO.Usage usage) {

        workspaceConnectionFacade.disconnectConnection(connectionId, usage, id);

        return true;
    }

    @QueryMapping(name = "connectionWorkflows")
    public List<ConnectionWorkflowDTO> connectionWorkflows(@Argument long connectionId) {
        return workspaceConnectionFacade.getConnectionWorkflows(connectionId);
    }

    @MutationMapping(name = "updateConnectionCredentials")
    public Boolean updateConnectionCredentials(@Argument UpdateConnectionCredentialsInput input) {
        workspaceConnectionFacade.updateConnectionCredentials(
            input.connectionId(), input.parameters(), input.version());

        return true;
    }

    @SuppressFBWarnings("EI")
    public record UpdateConnectionCredentialsInput(long connectionId, Map<String, Object> parameters, int version) {
    }

    @MutationMapping(name = "registerExistingConnection")
    public Long registerExistingConnection(@Argument RegisterExistingConnectionInput input) {
        ConnectionDTO connectionDTO = ConnectionDTO.builder()
            .authorizationType(input.authorizationType())
            .componentName(input.componentName())
            .connectionVersion(input.connectionVersion())
            .environmentId((int) input.environmentId())
            .name(input.name())
            .tags(toTags(input.tags()))
            .build();

        return workspaceConnectionFacade.registerExisting(
            input.workspaceId(), connectionDTO, input.credentialStoreType(), input.credentialRef());
    }

    public record RegisterExistingConnectionInput(
        @Nullable AuthorizationType authorizationType,
        String componentName,
        int connectionVersion,
        String credentialRef,
        CredentialStoreType credentialStoreType,
        long environmentId,
        String name,
        @Nullable List<TagInput> tags,
        long workspaceId) {

        public RegisterExistingConnectionInput {
            tags = tags == null ? null : List.copyOf(tags);
        }
    }

    public record TagInput(@Nullable Long id, String name) {
    }

    private static List<Tag> toTags(@Nullable List<TagInput> tagInputs) {
        if (tagInputs == null) {
            return List.of();
        }

        return tagInputs.stream()
            .map(tagInput -> {
                Long id = tagInput.id();

                return id == null ? new Tag(tagInput.name()) : new Tag(id, tagInput.name());
            })
            .toList();
    }
}
