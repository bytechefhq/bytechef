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

package com.bytechef.platform.mcp.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.dto.McpServerCatalogEntryDTO;
import com.bytechef.platform.configuration.service.McpServerCatalogService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.repository.ConnectionRepository;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.mcp.config.PlatformMcpIntTestConfiguration;
import com.bytechef.platform.mcp.config.PlatformMcpMethodSecurityTestConfiguration;
import com.bytechef.platform.mcp.config.PlatformMcpMethodSecurityTestConfiguration.TenantAdminCheck;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.repository.McpComponentRepository;
import com.bytechef.platform.mcp.repository.McpServerRepository;
import com.bytechef.platform.mcp.repository.McpToolRepository;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.mcp.web.McpServerTypeDefinition;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = PlatformMcpIntTestConfiguration.class)
class McpServerFacadeIntTest {

    private final ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);

    @Autowired
    private ConnectionRepository connectionRepository;

    private final ConnectionService connectionService = mock(ConnectionService.class);

    @MockitoBean
    private MailService mailService;

    private final McpServerCatalogService mcpServerCatalogService = mock(McpServerCatalogService.class);

    @Autowired
    private McpComponentService mcpComponentService;

    private McpServerFacade mcpServerFacade;

    @Autowired
    private McpServerService mcpServerService;

    @Autowired
    private McpToolService mcpToolService;

    @Autowired
    private McpComponentRepository mcpComponentRepository;

    @Autowired
    private McpServerRepository mcpServerRepository;

    @Autowired
    private McpToolRepository mcpToolRepository;

    @Autowired
    private TagService tagService;

    @MockitoBean
    private WorkflowService workflowService;

    private McpServer mcpServer;

    @BeforeEach
    void beforeEach() {
        mcpServerFacade = newMcpServerFacade(mcpToolNameResolvers(new TestMcpToolNameResolver()));

        mcpServer = mcpServerRepository.save(
            new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        mcpToolRepository.deleteAll();
        mcpComponentRepository.deleteAll();
        mcpServerRepository.deleteAll();
        connectionRepository.deleteAll();
    }

    private static void authenticateAsAdmin() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @Test
    void testCreateMcpComponentWithTools() {
        McpComponent mcpComponent = getMcpComponent();

        List<McpTool> mcpTools = List.of(getMcpTool("tool1"), getMcpTool("tool2"));

        McpComponent createdComponent = mcpServerFacade.create(mcpComponent, mcpTools);

        assertThat(createdComponent).isNotNull();
        assertThat(createdComponent.getId()).isNotNull();
        assertThat(createdComponent.getComponentName()).isEqualTo("test-component");
        assertThat(createdComponent.getMcpServerId()).isEqualTo(mcpServer.getId());

        List<McpTool> savedTools = mcpToolRepository.findAllByMcpComponentId(createdComponent.getId());

        assertThat(savedTools).hasSize(2);
        assertThat(savedTools).extracting("name")
            .containsExactlyInAnyOrder("tool1", "tool2");
    }

    @Test
    void testCreateMcpComponentWithEmptyTools() {
        McpComponent mcpComponent = getMcpComponent();

        McpComponent createdComponent = mcpServerFacade.create(mcpComponent, List.of());

        assertThat(createdComponent).isNotNull();
        assertThat(createdComponent.getId()).isNotNull();
        assertThat(createdComponent.getComponentName()).isEqualTo("test-component");

        List<McpTool> savedTools = mcpToolRepository.findAllByMcpComponentId(createdComponent.getId());

        assertThat(savedTools).isEmpty();
    }

    @Test
    void testUpdateMcpComponentWithTools() {
        McpComponent mcpComponent = mcpComponentRepository.save(getMcpComponent());

        McpTool originalTool = getMcpTool("original-tool", mcpComponent.getId());

        originalTool.setMcpComponentId(mcpComponent.getId());

        mcpToolRepository.save(originalTool);

        List<McpTool> newTools = List.of(
            getMcpTool("new-tool1", mcpComponent.getId()), getMcpTool("new-tool2", mcpComponent.getId()));

        mcpComponent.setComponentName("updated-component");

        McpComponent updatedComponent = mcpServerFacade.update(mcpComponent, null, newTools);

        assertThat(updatedComponent).isNotNull();
        assertThat(updatedComponent.getComponentName()).isEqualTo("test-component");

        List<McpTool> savedTools = mcpToolRepository.findAllByMcpComponentId(updatedComponent.getId());

        assertThat(savedTools).hasSize(2);
        assertThat(savedTools).extracting("name")
            .containsExactlyInAnyOrder("new-tool1", "new-tool2");
    }

    @Test
    void testUpdateMcpComponentKeepsToolEnabledState() {
        McpComponent mcpComponent = mcpComponentRepository.save(getMcpComponent());

        McpTool disabledTool = getMcpTool("kept-tool", mcpComponent.getId());

        disabledTool.setEnabled(false);

        mcpToolRepository.save(disabledTool);

        List<McpTool> newTools = List.of(
            getMcpTool("kept-tool", mcpComponent.getId()), getMcpTool("added-tool", mcpComponent.getId()));

        McpComponent updatedComponent = mcpServerFacade.update(mcpComponent, null, newTools);

        List<McpTool> savedTools = mcpToolRepository.findAllByMcpComponentId(updatedComponent.getId());

        assertThat(savedTools).extracting(McpTool::getName, McpTool::isEnabled)
            .containsExactlyInAnyOrder(tuple("kept-tool", false), tuple("added-tool", true));
    }

    @Test
    void testDeleteMcpComponent() {
        McpComponent mcpComponent = mcpComponentRepository.save(getMcpComponent());

        McpTool mcpTool = getMcpTool("test-tool", mcpComponent.getId());

        mcpTool.setMcpComponentId(mcpComponent.getId());

        mcpToolRepository.save(mcpTool);

        mcpServerFacade.deleteMcpComponent(Validate.notNull(mcpComponent.getId(), "id"));

        assertThat(mcpComponentRepository.findById(mcpComponent.getId())).isNotPresent();
        assertThat(mcpToolRepository.findAllByMcpComponentId(mcpComponent.getId())).isEmpty();
    }

    @Test
    void testDeleteMcpServer() {
        McpComponent mcpComponent = getMcpComponent();

        mcpComponentRepository.save(mcpComponent);

        mcpServerFacade.deleteMcpServer(Validate.notNull(mcpServer.getId(), "id"));

        assertThat(mcpServerRepository.findById(mcpServer.getId())).isNotPresent();
        assertThat(mcpComponentRepository.findAllByMcpServerId(mcpServer.getId())).isEmpty();
    }

    @Test
    void testGetMcpServerMcpComponents() {
        McpComponent component1 = getMcpComponent();

        component1.setComponentName("component1");

        mcpComponentRepository.save(component1);

        McpComponent component2 = getMcpComponent();

        component2.setComponentName("component2");

        mcpComponentRepository.save(component2);

        McpServer anotherServer = mcpServerRepository.save(
            new McpServer("another-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT));

        McpComponent anotherComponent = getMcpComponent();

        anotherComponent.setMcpServerId(anotherServer.getId());
        anotherComponent.setComponentName("another-component");

        mcpComponentRepository.save(anotherComponent);

        List<McpServer> servers = List.of(mcpServer, anotherServer);

        Map<McpServer, List<McpComponent>> serverComponents = mcpServerFacade.getMcpServerMcpComponents(servers);

        assertThat(serverComponents).hasSize(2);
        assertThat(serverComponents.get(mcpServer)).hasSize(2);
        assertThat(serverComponents.get(anotherServer)).hasSize(1);
        assertThat(serverComponents.get(mcpServer)).extracting("componentName")
            .containsExactlyInAnyOrder("component1", "component2");
        assertThat(serverComponents.get(anotherServer)).extracting("componentName")
            .containsExactly("another-component");
    }

    @Test
    void testUpdateMcpServerTags() {
        List<Tag> tags = List.of(new Tag("tag1"), new Tag("tag2"));

        List<Tag> savedTags = mcpServerFacade.updateMcpServerTags(mcpServer.getId(), tags);

        assertThat(savedTags).hasSize(2);
        assertThat(savedTags).extracting("name")
            .containsExactlyInAnyOrder("tag1", "tag2");
        assertThat(savedTags).allMatch(tag -> tag.getId() != null);
    }

    @Test
    void testCreateRejectsToolNameUsedByAnotherEntry() {
        authenticateAsAdmin();

        Connection personalConnection = saveConnection("gmail", "personal");
        Connection workConnection = saveConnection("gmail", "work");

        givenComponentTitle("gmail", "Gmail");

        mcpServerFacade.create(
            new McpComponent("gmail", 1, mcpServer.getId(), personalConnection.getId()),
            List.of(getMcpTool("sendEmail")));

        McpComponent workMcpComponent = new McpComponent("gmail", 1, mcpServer.getId(), workConnection.getId());
        List<McpTool> workMcpTools = List.of(getMcpTool("sendEmail"));

        assertThatThrownBy(() -> mcpServerFacade.create(workMcpComponent, workMcpTools))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("GMAIL_SENDEMAIL is already used by Gmail (personal). Give this tool a Tool Name.");

        assertThat(mcpComponentRepository.findAllByMcpServerId(mcpServer.getId())).hasSize(1);
    }

    @Test
    void testCreateRejectsToolNameUsedByAnEntryWithoutConnection() {
        when(componentDefinitionService.fetchComponentDefinition("httpClient", 1)).thenReturn(Optional.empty());

        mcpServerFacade.create(
            new McpComponent("httpClient", 1, mcpServer.getId(), null),
            List.of(getMcpTool("get", Map.of("toolName", "FETCH"))));

        McpComponent mcpComponent = new McpComponent("slack", 1, mcpServer.getId(), null);
        List<McpTool> mcpTools = List.of(getMcpTool("sendMessage", Map.of("toolName", "FETCH")));

        assertThatThrownBy(() -> mcpServerFacade.create(mcpComponent, mcpTools))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("FETCH is already used by httpClient. Give this tool a Tool Name.");
    }

    @Test
    void testCreateRejectsToolNameRepeatedWithinTheEntry() {
        when(componentDefinitionService.fetchComponentDefinition("httpClient", 1)).thenReturn(Optional.empty());

        McpComponent mcpComponent = new McpComponent("httpClient", 1, mcpServer.getId(), null);
        List<McpTool> mcpTools = List.of(
            getMcpTool("get", Map.of("toolName", "FETCH")), getMcpTool("post", Map.of("toolName", "FETCH")));

        assertThatThrownBy(() -> mcpServerFacade.create(mcpComponent, mcpTools))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("FETCH is used by more than one tool of this entry. Give this tool a Tool Name.");

        assertThat(mcpComponentRepository.findAllByMcpServerId(mcpServer.getId())).isEmpty();
    }

    @Test
    void testSaveRejectsSecondEntryOfTheSameComponentWithoutConnection() {
        mcpComponentRepository.save(new McpComponent("httpClient", 1, mcpServer.getId(), null));

        McpComponent duplicateMcpComponent = new McpComponent("httpClient", 1, mcpServer.getId(), null);

        assertThatThrownBy(() -> mcpComponentRepository.save(duplicateMcpComponent))
            .rootCause()
            .hasMessageContaining("uk_mcp_component_name_version_server_connection");
    }

    @Test
    void testCreateRejectsRemoteToolNameClashWithExcludeAdvice() {
        authenticateAsAdmin();

        Connection notionConnection = saveConnection("mcpClient", "Notion");
        Connection linearConnection = saveConnection("mcpClient", "Linear");

        givenComponentTitle("mcpClient", "MCP Client");

        mcpServerFacade.create(
            new McpComponent("mcpClient", 1, mcpServer.getId(), notionConnection.getId()),
            List.of(getMcpTool("mcpTools", Map.of("remoteToolNames", List.of("search", "fetch")))));

        McpComponent linearMcpComponent = new McpComponent(
            "mcpClient", 1, mcpServer.getId(), linearConnection.getId());
        List<McpTool> linearMcpTools = List.of(
            getMcpTool("mcpTools", Map.of("remoteToolNames", List.of("list_issues", "search"))));

        assertThatThrownBy(() -> mcpServerFacade.create(linearMcpComponent, linearMcpTools))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("search is already used by MCP Client (Notion). Exclude this tool.");
    }

    @Test
    void testUpdateDoesNotClashWithItself() {
        authenticateAsAdmin();

        Connection connection = saveConnection("gmail", "personal");

        McpComponent mcpComponent = mcpServerFacade.create(
            new McpComponent("gmail", 1, mcpServer.getId(), connection.getId()), List.of(getMcpTool("sendEmail")));

        mcpServerFacade.create(
            new McpComponent("slack", 1, mcpServer.getId(), null), List.of(getMcpTool("sendMessage")));

        McpComponent updatedMcpComponent = mcpServerFacade.update(
            mcpComponent, null, List.of(getMcpTool("sendEmail", mcpComponent.getId())));

        assertThat(mcpToolRepository.findAllByMcpComponentId(updatedMcpComponent.getId()))
            .extracting(McpTool::getName)
            .containsExactly("sendEmail");
    }

    @Test
    void testUpdateRejectsToolNameUsedByAnotherEntry() {
        mcpServerFacade.create(
            new McpComponent("slack", 1, mcpServer.getId(), null), List.of(getMcpTool("sendMessage")));

        McpComponent mcpComponent = mcpServerFacade.create(
            new McpComponent("gmail", 1, mcpServer.getId(), null), List.of(getMcpTool("sendEmail")));

        givenComponentTitle("slack", "Slack");

        List<McpTool> mcpTools = List.of(
            getMcpTool("sendEmail", Map.of("toolName", "SLACK_SENDMESSAGE"), mcpComponent.getId()));

        assertThatThrownBy(() -> mcpServerFacade.update(mcpComponent, null, mcpTools))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("SLACK_SENDMESSAGE is already used by Slack. Give this tool a Tool Name.");
    }

    @Test
    void testCreateSkipsCheckWhenNoResolver() {
        authenticateAsAdmin();

        McpServerFacade mcpServerFacadeWithoutResolver = newMcpServerFacade(mcpToolNameResolvers());

        Connection personalConnection = saveConnection("gmail", "personal");
        Connection workConnection = saveConnection("gmail", "work");

        mcpServerFacadeWithoutResolver.create(
            new McpComponent("gmail", 1, mcpServer.getId(), personalConnection.getId()),
            List.of(getMcpTool("sendEmail")));
        mcpServerFacadeWithoutResolver.create(
            new McpComponent("gmail", 1, mcpServer.getId(), workConnection.getId()),
            List.of(getMcpTool("sendEmail")));

        assertThat(mcpComponentRepository.findAllByMcpServerId(mcpServer.getId())).hasSize(2);
    }

    @Test
    void testGetMcpComponentCatalogEntriesMatchesMcpClientConnectionUrls() {
        McpServerCatalogEntryDTO notionCatalogEntry = getMcpServerCatalogEntry(
            "notion", "https://example.com/Notion");
        McpServerCatalogEntryDTO workspaceCatalogEntry = getMcpServerCatalogEntry(
            "workspace", "https://{workspace}.example.org/mcp");

        when(mcpServerCatalogService.getMcpServerCatalog())
            .thenReturn(List.of(notionCatalogEntry, workspaceCatalogEntry));

        Connection notionConnection = saveConnection("mcpClient", "Notion");
        Connection customConnection = saveConnection("mcpClient", "Custom");
        Connection gmailConnection = saveConnection("gmail", "Notion");

        McpComponent notionMcpComponent = getSavedMcpComponent("mcpClient", 1L, notionConnection.getId());
        McpComponent customMcpComponent = getSavedMcpComponent("mcpClient", 2L, customConnection.getId());
        McpComponent connectionlessMcpComponent = getSavedMcpComponent("mcpClient", 3L, null);
        McpComponent gmailMcpComponent = getSavedMcpComponent("gmail", 4L, gmailConnection.getId());

        when(connectionService.getConnections(anyList())).thenReturn(List.of(notionConnection, customConnection));

        Map<Long, McpServerCatalogEntryDTO> mcpComponentCatalogEntries = mcpServerFacade.getMcpComponentCatalogEntries(
            List.of(notionMcpComponent, customMcpComponent, connectionlessMcpComponent, gmailMcpComponent));

        assertThat(mcpComponentCatalogEntries).containsExactly(Map.entry(1L, notionCatalogEntry));

        verify(connectionService, times(1)).getConnections(
            List.of(notionConnection.getId(), customConnection.getId()));
    }

    @Test
    void testGetMcpComponentCatalogEntriesSkipsConnectionsWithoutMcpClientEntries() {
        McpComponent gmailMcpComponent = getSavedMcpComponent("gmail", 4L, 7L);

        Map<Long, McpServerCatalogEntryDTO> mcpComponentCatalogEntries = mcpServerFacade.getMcpComponentCatalogEntries(
            List.of(gmailMcpComponent));

        assertThat(mcpComponentCatalogEntries).isEmpty();

        verify(connectionService, never()).getConnections(anyList());
    }

    private static McpComponent getSavedMcpComponent(String componentName, long id, Long connectionId) {
        McpComponent mcpComponent = new McpComponent(componentName, 1, 1L, connectionId);

        mcpComponent.setId(id);

        return mcpComponent;
    }

    private static McpServerCatalogEntryDTO getMcpServerCatalogEntry(String slug, String url) {
        return new McpServerCatalogEntryDTO(slug, slug, null, url, List.of(), "httpStreamable", null, null, null);
    }

    private void givenComponentTitle(String componentName, String title) {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getTitle()).thenReturn(title);
        when(componentDefinitionService.fetchComponentDefinition(componentName, 1))
            .thenReturn(Optional.of(componentDefinition));
    }

    private Connection saveConnection(String componentName, String name) {
        Connection connection = new Connection();

        connection.setComponentName(componentName);
        connection.setConnectionVersion(1);
        connection.setName(name);
        connection.setParameters(Map.of("url", "https://example.com/" + name));

        Connection savedConnection = connectionRepository.save(connection);

        when(connectionService.getConnection(savedConnection.getId())).thenReturn(savedConnection);

        return savedConnection;
    }

    private McpServerFacade newMcpServerFacade(ObjectProvider<McpToolNameResolver> mcpToolNameResolvers) {
        return new McpServerFacadeImpl(
            componentDefinitionService, connectionService, mcpComponentService,
            mcpServerCatalogServices(mcpServerCatalogService), mcpServerService, mcpServerTypeDefinitions(),
            mcpToolNameResolvers, mcpToolService, tagService,
            new McpServerAccessFacadeImpl(mcpServerService, mcpToolService));
    }

    private McpComponent getMcpComponent() {
        return new McpComponent("test-component", 1, mcpServer.getId(), null);
    }

    private McpTool getMcpTool(String name) {
        return new McpTool(name, Map.of());
    }

    private McpTool getMcpTool(String name, long mcpComponentId) {
        return new McpTool(name, Map.of(), mcpComponentId);
    }

    private McpTool getMcpTool(String name, Map<String, ?> parameters) {
        return new McpTool(name, parameters);
    }

    private McpTool getMcpTool(String name, Map<String, ?> parameters, long mcpComponentId) {
        return new McpTool(name, parameters, mcpComponentId);
    }

    @Test
    void testEmbeddedMcpServerIsRejected() {
        McpServer embeddedMcpServer = saveEmbeddedMcpServer();

        long embeddedMcpServerId = embeddedMcpServer.getId();

        assertRejected(() -> mcpServerFacade.getMcpServer(embeddedMcpServerId));
        assertRejected(() -> mcpServerFacade.updateMcpServer(embeddedMcpServerId, "Renamed", false, null, null));
        assertRejected(() -> mcpServerFacade.rotateMcpServerSecretKey(embeddedMcpServerId));
        assertRejected(() -> mcpServerFacade.updateMcpServerTags(embeddedMcpServerId, List.of()));
        assertRejected(() -> mcpServerFacade.getMcpServerMcpComponents(embeddedMcpServerId));
        assertRejected(() -> mcpServerFacade.deleteMcpServer(embeddedMcpServerId));

        McpServer currentMcpServer = mcpServerService.getMcpServer(embeddedMcpServerId);

        assertThat(currentMcpServer.getName()).isEqualTo("embedded-server");
    }

    @Test
    void testEmbeddedMcpComponentIsRejected() {
        McpServer embeddedMcpServer = saveEmbeddedMcpServer();

        long embeddedMcpServerId = embeddedMcpServer.getId();

        McpComponent embeddedMcpComponent = mcpComponentService.create(
            new McpComponent("component", 1, embeddedMcpServerId, null));

        long embeddedMcpComponentId = embeddedMcpComponent.getId();

        McpComponent changedMcpComponent = new McpComponent(
            "component", 1, embeddedMcpServerId, null, embeddedMcpComponent.getVersion());

        changedMcpComponent.setId(embeddedMcpComponentId);

        assertRejected(
            () -> mcpServerFacade.createMcpComponent(new McpComponent("component", 1, embeddedMcpServerId, null)));
        assertRejected(
            () -> mcpServerFacade.create(new McpComponent("component", 1, embeddedMcpServerId, null),
                List.of()));
        assertRejected(() -> mcpServerFacade.getMcpComponent(embeddedMcpComponentId));
        assertRejected(() -> mcpServerFacade.getMcpComponentMcpTools(embeddedMcpComponentId));
        assertRejected(() -> mcpServerFacade.update(changedMcpComponent, null, List.of()));
        assertRejected(() -> mcpServerFacade.deleteMcpComponent(embeddedMcpComponentId));

        assertThat(mcpComponentService.getMcpServerMcpComponents(embeddedMcpServerId)).hasSize(1);
    }

    @Test
    void testEmbeddedMcpToolIsRejected() {
        McpServer embeddedMcpServer = saveEmbeddedMcpServer();

        McpComponent embeddedMcpComponent = mcpComponentService.create(
            new McpComponent("component", 1, embeddedMcpServer.getId(), null));

        long embeddedMcpComponentId = embeddedMcpComponent.getId();

        McpTool embeddedMcpTool = mcpToolService.create(getMcpTool("tool", embeddedMcpComponentId));

        long embeddedMcpToolId = embeddedMcpTool.getId();

        assertRejected(() -> mcpServerFacade.createMcpTool(getMcpTool("other", embeddedMcpComponentId)));
        assertRejected(() -> mcpServerFacade.fetchMcpTool(embeddedMcpToolId));
        assertRejected(() -> mcpServerFacade.updateMcpTool(embeddedMcpTool));
        assertRejected(() -> mcpServerFacade.deleteMcpTool(embeddedMcpTool));

        assertThat(mcpToolService.getMcpComponentMcpTools(embeddedMcpComponentId)).hasSize(1);
    }

    @Test
    void testMovingAnMcpToolIntoAnEmbeddedMcpComponentIsRejected() {
        McpServer embeddedMcpServer = saveEmbeddedMcpServer();

        McpComponent embeddedMcpComponent = mcpComponentService.create(
            new McpComponent("component", 1, embeddedMcpServer.getId(), null));
        McpComponent mcpComponent = mcpComponentService.create(
            new McpComponent("component", 1, mcpServer.getId(), null));

        McpTool mcpTool = mcpToolService.create(getMcpTool("tool", mcpComponent.getId()));

        mcpTool.setMcpComponentId(embeddedMcpComponent.getId());

        assertRejected(() -> mcpServerFacade.updateMcpTool(mcpTool));
    }

    @Test
    void testListingsOmitEmbeddedMcpComponentsAndTools() {
        McpServer embeddedMcpServer = saveEmbeddedMcpServer();

        McpComponent embeddedMcpComponent = mcpComponentService.create(
            new McpComponent("component", 1, embeddedMcpServer.getId(), null));
        McpComponent mcpComponent = mcpComponentService.create(
            new McpComponent("component", 1, mcpServer.getId(), null));

        mcpToolService.create(getMcpTool("embedded-tool", embeddedMcpComponent.getId()));

        McpTool mcpTool = mcpToolService.create(getMcpTool("tool", mcpComponent.getId()));

        assertThat(mcpServerFacade.getMcpComponents())
            .extracting(McpComponent::getId)
            .containsExactly(mcpComponent.getId());
        assertThat(mcpServerFacade.getMcpTools())
            .extracting(McpTool::getId)
            .containsExactly(mcpTool.getId());
    }

    @Test
    void testMcpServerTypeWithoutADefinitionIsRejected() {
        McpServerFacade mcpServerFacadeWithoutDefinitions = new McpServerFacadeImpl(
            componentDefinitionService, connectionService, mcpComponentService, mcpServerCatalogServices(),
            mcpServerService, new StaticListableBeanFactory().getBeanProvider(McpServerTypeDefinition.class),
            mcpToolNameResolvers(), mcpToolService, tagService,
            new McpServerAccessFacadeImpl(mcpServerService, mcpToolService));

        long mcpServerId = mcpServer.getId();

        assertRejected(() -> mcpServerFacadeWithoutDefinitions.getMcpServer(mcpServerId));
        assertThat(mcpServerFacadeWithoutDefinitions.getMcpComponents()).isEmpty();
    }

    private static void assertRejected(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("can only be administered through their own MCP server operations");
    }

    private static ObjectProvider<McpServerTypeDefinition> mcpServerTypeDefinitions() {
        StaticListableBeanFactory staticListableBeanFactory = new StaticListableBeanFactory();

        staticListableBeanFactory.addBean("automation", new TestMcpServerTypeDefinition(PlatformType.AUTOMATION, true));
        staticListableBeanFactory.addBean("embedded", new TestMcpServerTypeDefinition(PlatformType.EMBEDDED, false));

        return staticListableBeanFactory.getBeanProvider(McpServerTypeDefinition.class);
    }

    private static ObjectProvider<McpToolNameResolver> mcpToolNameResolvers(McpToolNameResolver... resolvers) {
        StaticListableBeanFactory staticListableBeanFactory = new StaticListableBeanFactory();

        for (McpToolNameResolver resolver : resolvers) {
            staticListableBeanFactory.addBean("mcpToolNameResolver", resolver);
        }

        return staticListableBeanFactory.getBeanProvider(McpToolNameResolver.class);
    }

    private static ObjectProvider<McpServerCatalogService> mcpServerCatalogServices(
        McpServerCatalogService... mcpServerCatalogServices) {

        StaticListableBeanFactory staticListableBeanFactory = new StaticListableBeanFactory();

        for (McpServerCatalogService mcpServerCatalogService : mcpServerCatalogServices) {
            staticListableBeanFactory.addBean("mcpServerCatalogService", mcpServerCatalogService);
        }

        return staticListableBeanFactory.getBeanProvider(McpServerCatalogService.class);
    }

    private McpServer saveEmbeddedMcpServer() {
        return mcpServerRepository.save(
            new McpServer("embedded-server", PlatformType.EMBEDDED, Environment.DEVELOPMENT));
    }

    @Nested
    @Import({
        PlatformMcpMethodSecurityTestConfiguration.class, McpServerFacadeIntTest.MethodSecurityFacadeConfiguration.class
    })
    class MethodSecurity {

        @Autowired
        private PermissionEvaluator permissionEvaluator;

        @Autowired
        private TenantAdminCheck tenantAdminCheck;

        @Autowired
        private McpServerFacade securedMcpServerFacade;

        @BeforeEach
        void setAuthentication() {
            SecurityContextHolder.getContext()
                .setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                        "viewer", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        }

        @AfterEach
        void clearAuthentication() {
            SecurityContextHolder.clearContext();

            reset(permissionEvaluator, tenantAdminCheck);
        }

        @Test
        void testCreateMcpToolRequiresComponentEditor() {
            McpTool mcpTool = new McpTool("tool", Map.of(), 5L);

            assertThatThrownBy(() -> securedMcpServerFacade.createMcpTool(mcpTool))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(5L), eq("McpComponent"), eq("MCP_EDIT"));
        }

        @Test
        void testDeleteMcpToolRequiresEditor() {
            McpTool mcpTool = new McpTool(9L, "tool", Map.of(), 5L);

            assertThatThrownBy(() -> securedMcpServerFacade.deleteMcpTool(mcpTool))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(9L), eq("McpTool"), eq("MCP_EDIT"));
        }

        @Test
        void testGetEditableMcpServerSecretKeyRequiresEditor() {
            assertThatThrownBy(() -> securedMcpServerFacade.getEditableMcpServerSecretKey(7L))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(7L), eq("McpServer"), eq("MCP_EDIT"));
        }

        @Test
        void testGetMcpComponentsRequiresTenantAdmin() {
            assertThatThrownBy(() -> securedMcpServerFacade.getMcpComponents())
                .isInstanceOf(AccessDeniedException.class);

            verify(tenantAdminCheck).isTenantAdmin();
        }

        @Test
        void testGetMcpToolsRequiresTenantAdmin() {
            assertThatThrownBy(() -> securedMcpServerFacade.getMcpTools())
                .isInstanceOf(AccessDeniedException.class);

            verify(tenantAdminCheck).isTenantAdmin();
        }

        @Test
        void testRotateMcpServerSecretKeyRequiresEditor() {
            assertThatThrownBy(() -> securedMcpServerFacade.rotateMcpServerSecretKey(7L))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(7L), eq("McpServer"), eq("MCP_EDIT"));
        }

        @Test
        void testUpdateMcpServerRequiresEditor() {
            assertThatThrownBy(() -> securedMcpServerFacade.updateMcpServer(7L, "name", true, null, null))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(7L), eq("McpServer"), eq("MCP_EDIT"));
        }

        @Test
        void testUpdateMcpToolRequiresEditor() {
            McpTool mcpTool = new McpTool(9L, "tool", Map.of(), 5L);

            assertThatThrownBy(() -> securedMcpServerFacade.updateMcpTool(mcpTool))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(9L), eq("McpTool"), eq("MCP_EDIT"));
        }

        @Test
        void testUpdateMcpToolRequiresEditorOfTheTargetComponent() {
            McpTool mcpTool = new McpTool(9L, "tool", Map.of(), 6L);

            when(permissionEvaluator.hasPermission(any(), eq(9L), eq("McpTool"), eq("MCP_EDIT"))).thenReturn(true);

            assertThatThrownBy(() -> securedMcpServerFacade.updateMcpTool(mcpTool))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(6L), eq("McpComponent"), eq("MCP_EDIT"));
        }

        @Test
        void testDeleteMcpServerRequiresMcpDelete() {
            assertThatThrownBy(() -> securedMcpServerFacade.deleteMcpServer(3L))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(3L), eq("McpServer"), eq("MCP_DELETE"));
        }

        @Test
        void testUpdateMcpServerTagsRequiresEditor() {
            assertThatThrownBy(() -> securedMcpServerFacade.updateMcpServerTags(3L, List.of()))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(3L), eq("McpServer"), eq("MCP_EDIT"));
        }

        @Test
        void testCreateMcpComponentRequiresServerEditor() {
            McpComponent mcpComponent = new McpComponent("component", 1, 3L, null);

            assertThatThrownBy(() -> securedMcpServerFacade.create(mcpComponent, List.of()))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(3L), eq("McpServer"), eq("MCP_EDIT"));
        }

        @Test
        void testUpdateMcpComponentRequiresEditor() {
            McpComponent mcpComponent = new McpComponent("component", 1, 3L, null);

            mcpComponent.setId(4L);

            assertThatThrownBy(() -> securedMcpServerFacade.update(mcpComponent, null, List.of()))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(4L), eq("McpComponent"), eq("MCP_EDIT"));
        }

        @Test
        void testGetMcpComponentRequiresComponentViewer() {
            assertThatThrownBy(() -> securedMcpServerFacade.getMcpComponent(7L))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(7L), eq("McpComponent"), eq("MCP_VIEW"));
        }

        @Test
        void testGetMcpComponentMcpToolsRequiresComponentViewer() {
            assertThatThrownBy(() -> securedMcpServerFacade.getMcpComponentMcpTools(5L))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(5L), eq("McpComponent"), eq("MCP_VIEW"));
        }

        @Test
        void testGetMcpServerMcpComponentsRequiresServerViewer() {
            assertThatThrownBy(() -> securedMcpServerFacade.getMcpServerMcpComponents(3L))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(3L), eq("McpServer"), eq("MCP_VIEW"));
        }

        @Test
        void testGetMcpServerSecretKeyRequiresEditor() {
            long mcpServerId = mcpServer.getId();

            assertThatThrownBy(() -> securedMcpServerFacade.getMcpServerSecretKey(mcpServerId))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(mcpServerId), eq("McpServer"), eq("MCP_EDIT"));
        }

        @Test
        void testGetMcpServerSecretKeyReturnsTheKeyToAnEditor() {
            long mcpServerId = mcpServer.getId();

            when(permissionEvaluator.hasPermission(any(), eq(mcpServerId), eq("McpServer"), eq("MCP_EDIT")))
                .thenReturn(true);

            assertThat(securedMcpServerFacade.getMcpServerSecretKey(mcpServerId))
                .isEqualTo(mcpServer.getSecretKey());
        }

        @Test
        void testDeleteMcpComponentRequiresEditor() {
            assertThatThrownBy(() -> securedMcpServerFacade.deleteMcpComponent(4L))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionEvaluator).hasPermission(any(), eq(4L), eq("McpComponent"), eq("MCP_EDIT"));
        }
    }

    private record TestMcpServerTypeDefinition(PlatformType type, boolean sharedAdministration)
        implements McpServerTypeDefinition {

        @Override
        public PlatformType getType() {
            return type;
        }

        @Override
        public boolean isSharedAdministration() {
            return sharedAdministration;
        }

        @Override
        public String resolvePath(String secretKey) {
            return "/" + secretKey;
        }
    }

    private static final class TestMcpToolNameResolver implements McpToolNameResolver {

        @Override
        public List<ResolvedToolName> resolveToolNames(McpComponent mcpComponent, List<McpTool> mcpTools) {
            List<ResolvedToolName> resolvedToolNames = new ArrayList<>();

            for (McpTool mcpTool : mcpTools) {
                Map<String, ?> parameters = mcpTool.getParameters();

                if (parameters.get("remoteToolNames") instanceof List<?> remoteToolNames) {
                    for (Object remoteToolName : remoteToolNames) {
                        resolvedToolNames.add(new ResolvedToolName(String.valueOf(remoteToolName), false));
                    }

                    continue;
                }

                if (parameters.get("toolName") instanceof String toolName) {
                    resolvedToolNames.add(new ResolvedToolName(toolName, true));

                    continue;
                }

                String defaultToolName = mcpComponent.getComponentName() + "_" + mcpTool.getName();

                resolvedToolNames.add(new ResolvedToolName(defaultToolName.toUpperCase(Locale.ROOT), true));
            }

            return resolvedToolNames;
        }
    }

    static class MethodSecurityFacadeConfiguration {

        @Bean
        McpServerFacade securedMcpServerFacade(
            McpComponentService mcpComponentService, McpServerService mcpServerService, McpToolService mcpToolService,
            TagService tagService) {

            return new McpServerFacadeImpl(
                mock(ComponentDefinitionService.class), mock(ConnectionService.class), mcpComponentService,
                mcpServerCatalogServices(), mcpServerService, mcpServerTypeDefinitions(), mcpToolNameResolvers(),
                mcpToolService, tagService,
                new McpServerAccessFacadeImpl(mcpServerService, mcpToolService));
        }
    }
}
