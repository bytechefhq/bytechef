/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorGenerationJob;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorAiService;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorGenerationJobService;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.apiconnector.file.storage.ApiConnectorFileStorage;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApiConnectorFacadeTest {

    private static final String DOCUMENTATION_URL = "https://docs.example.com";
    private static final String SPECIFICATION = """
        openapi: 3.0.0
        info:
          title: Pet Store
          description: Manages pets.
          version: 1.0.0
        servers:
          - url: https://api.example.com
        paths:
          /pets:
            get:
              operationId: listPets
              summary: List pets
              responses:
                '200':
                  description: The pets.
        """;

    private final ApiConnectorAiService apiConnectorAiService = mock(ApiConnectorAiService.class);
    private final ApiConnectorFileStorage apiConnectorFileStorage = mock(ApiConnectorFileStorage.class);
    private final ApiConnectorGenerationJobFacade apiConnectorGenerationJobFacade =
        mock(ApiConnectorGenerationJobFacade.class);
    private final ApiConnectorGenerationJobService apiConnectorGenerationJobService =
        mock(ApiConnectorGenerationJobService.class);
    private final ApiConnectorService apiConnectorService = mock(ApiConnectorService.class);
    private final FileEntry newDefinition = new FileEntry("definition.json", "file:///new-definition.json");
    private final FileEntry newSpecification = new FileEntry("specification.yaml", "file:///new-specification.yaml");
    private final FileEntry oldDefinition = new FileEntry("definition.json", "file:///old-definition.json");
    private final FileEntry oldSpecification = new FileEntry("specification.yaml", "file:///old-specification.yaml");

    private ApiConnectorFacade apiConnectorFacade;

    @BeforeEach
    void beforeEach() {
        apiConnectorFacade = secure(
            new ApiConnectorFacadeImpl(
                apiConnectorAiService, apiConnectorFileStorage, apiConnectorGenerationJobFacade,
                apiConnectorGenerationJobService, apiConnectorService));

        when(apiConnectorFileStorage.storeApiConnectorDefinition(anyString(), anyString())).thenReturn(newDefinition);
        when(apiConnectorFileStorage.storeApiConnectorSpecification(anyString(), anyString()))
            .thenReturn(newSpecification);
        when(apiConnectorService.create(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(apiConnectorService.update(any())).thenAnswer(invocation -> invocation.getArgument(0));

        authenticate("ROLE_ADMIN");
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCreateApiConnectorStoresTheSpecificationAndItsDefinition() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", "<svg/>", SPECIFICATION);

        assertThat(apiConnector.getName()).isEqualTo("pet.store");
        assertThat(apiConnector.getTitle()).isEqualTo("Pet Store");
        assertThat(apiConnector.getIcon()).isEqualTo("<svg/>");
        assertThat(apiConnector.getDefinition()).isEqualTo(newDefinition);
        assertThat(apiConnector.getSpecification()).isEqualTo(newSpecification);
        assertThat(apiConnector.getEnabled()).isFalse();

        ArgumentCaptor<String> definitionCaptor = ArgumentCaptor.forClass(String.class);

        verify(apiConnectorFileStorage).storeApiConnectorDefinition(anyString(), definitionCaptor.capture());

        Map<String, ?> definition = JsonUtils.readMap(definitionCaptor.getValue());

        assertThat(definition.get("name")).isEqualTo("pet.store");
        assertThat(definition.get("title")).isEqualTo("Pet Store");
        assertThat(definitionCaptor.getValue()).contains("listPets");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "servers:\n  - url: https://api.example.com\n",
        "components:\n  schemas:\n    Pet:\n      type: object\n",
        "servers:\n  - url: https://api.example.com\ncomponents:\n  securitySchemes:\n    key:\n      type: http\n" +
            "      scheme: bearer\n"
    })
    void testCreateApiConnectorAcceptsASpecificationWithOrWithoutServersAndComponents(String sections) {
        String specification = SPECIFICATION.replace("servers:\n  - url: https://api.example.com\n", "") + sections;

        apiConnectorFacade.createApiConnector("pet-store", null, specification);

        ArgumentCaptor<String> definitionCaptor = ArgumentCaptor.forClass(String.class);

        verify(apiConnectorFileStorage).storeApiConnectorDefinition(anyString(), definitionCaptor.capture());

        assertThat(definitionCaptor.getValue()).contains("listPets");
    }

    @Test
    void testCreateApiConnectorRejectsATakenName() {
        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(createApiConnector(2L)));

        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("already exists");

        verify(apiConnectorService, never()).create(any());
        verify(apiConnectorService, never()).update(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "../../etc/passwd", "a/b", "a\\b", "..", " ", "-lead", "trail-"
    })
    void testCreateApiConnectorRejectsAnUnsafeName(String name) {
        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector(name, null, SPECIFICATION))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("Invalid API connector name");

        verifyNoInteractions(apiConnectorFileStorage);
    }

    @Test
    void testCreateApiConnectorRemovesTheStoredFilesWhenTheSaveFails() {
        when(apiConnectorService.create(any())).thenThrow(new IllegalStateException("duplicate name"));

        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION))
            .isInstanceOf(IllegalStateException.class);

        verify(apiConnectorFileStorage).deleteApiConnectorDefinition(newDefinition);
        verify(apiConnectorFileStorage).deleteApiConnectorSpecification(newSpecification);
    }

    @Test
    void testCreateApiConnectorDeletesTheTemporarySpecificationFile() throws IOException {
        Set<Path> temporaryFiles = getTemporarySpecificationFiles();

        apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        assertThat(getTemporarySpecificationFiles()).isSubsetOf(temporaryFiles);
    }

    @Test
    void testCreateApiConnectorDeletesTheTemporarySpecificationFileWhenTheSpecificationIsInvalid()
        throws IOException {

        Set<Path> temporaryFiles = getTemporarySpecificationFiles();

        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector("pet-store", null, "openapi: 3.0.0"))
            .isInstanceOf(ConfigurationException.class);

        assertThat(getTemporarySpecificationFiles()).isSubsetOf(temporaryFiles);
    }

    @Test
    void testDeleteApiConnectorDeletesTheConnectorAndItsFiles() {
        when(apiConnectorService.getApiConnector(1L)).thenReturn(createApiConnector(1L));

        apiConnectorFacade.deleteApiConnector(1L);

        verify(apiConnectorService).delete(1L);
        verify(apiConnectorFileStorage).deleteApiConnectorDefinition(oldDefinition);
        verify(apiConnectorFileStorage).deleteApiConnectorSpecification(oldSpecification);
    }

    @Test
    void testFileCleanupWaitsForTheTransactionOutcome() {
        ApiConnector apiConnector = createApiConnector(1L);

        when(apiConnectorService.getApiConnector(1L)).thenReturn(apiConnector);
        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(apiConnector));

        TransactionSynchronizationManager.initSynchronization();

        try {
            apiConnectorFacade.updateApiConnector(1L, null, null, SPECIFICATION, 3);

            verify(apiConnectorFileStorage, never()).deleteApiConnectorDefinition(any());

            List<TransactionSynchronization> transactionSynchronizations =
                TransactionSynchronizationManager.getSynchronizations();

            assertThat(transactionSynchronizations).hasSize(1);

            TransactionSynchronization transactionSynchronization = transactionSynchronizations.getFirst();

            transactionSynchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(apiConnectorFileStorage).deleteApiConnectorDefinition(newDefinition);
        verify(apiConnectorFileStorage).deleteApiConnectorSpecification(newSpecification);
        verify(apiConnectorFileStorage, never()).deleteApiConnectorDefinition(oldDefinition);
        verify(apiConnectorFileStorage, never()).deleteApiConnectorSpecification(oldSpecification);
    }

    @Test
    void testImportOpenApiSpecificationReplacesAnExistingConnector() {
        ApiConnector apiConnector = createApiConnector(1L);

        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(apiConnector));

        apiConnectorFacade.importOpenApiSpecification("pet-store", SPECIFICATION, 3);

        verify(apiConnectorService).update(apiConnector);
        verify(apiConnectorFileStorage).deleteApiConnectorDefinition(oldDefinition);
        verify(apiConnectorFileStorage).deleteApiConnectorSpecification(oldSpecification);

        assertThat(apiConnector.getDefinition()).isEqualTo(newDefinition);
    }

    @Test
    void testImportOpenApiSpecificationRejectsAStaleVersion() {
        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(createApiConnector(1L)));

        assertThatThrownBy(() -> apiConnectorFacade.importOpenApiSpecification("pet-store", SPECIFICATION, 2))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("modified by someone else");

        verify(apiConnectorService, never()).update(any());
        verifyNoInteractions(apiConnectorFileStorage);
    }

    @Test
    void testImportOpenApiSpecificationRejectsAVersionForADeletedConnector() {
        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> apiConnectorFacade.importOpenApiSpecification("pet-store", SPECIFICATION, 3))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("modified by someone else");

        verify(apiConnectorService, never()).create(any());
        verifyNoInteractions(apiConnectorFileStorage);
    }

    @Test
    void testStartGenerateFromDocumentationPreviewStartsTheJob() {
        ApiConnectorGenerationJob apiConnectorGenerationJob = new ApiConnectorGenerationJob();

        apiConnectorGenerationJob.setId("job-1");

        when(apiConnectorGenerationJobService.create(DOCUMENTATION_URL)).thenReturn(apiConnectorGenerationJob);

        assertThat(apiConnectorFacade.startGenerateFromDocumentationPreview(DOCUMENTATION_URL, "Only pets"))
            .isSameAs(apiConnectorGenerationJob);

        verify(apiConnectorGenerationJobFacade).generateOpenApiSpecificationAsync(
            "job-1", DOCUMENTATION_URL, "Only pets");
    }

    @Test
    void testStartGenerateFromDocumentationPreviewRequiresTheAiService() {
        ApiConnectorFacade apiConnectorFacadeWithoutAi = new ApiConnectorFacadeImpl(
            null, apiConnectorFileStorage, null, apiConnectorGenerationJobService, apiConnectorService);

        assertThatThrownBy(
            () -> apiConnectorFacadeWithoutAi.startGenerateFromDocumentationPreview(DOCUMENTATION_URL, null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("AI service is not configured");

        verifyNoInteractions(apiConnectorGenerationJobService);
    }

    @Test
    void testUpdateApiConnectorKeepsTheNameAndIconWhenOmitted() {
        ApiConnector apiConnector = createApiConnector(1L);

        when(apiConnectorService.getApiConnector(1L)).thenReturn(apiConnector);
        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(apiConnector));

        ApiConnector updatedApiConnector = apiConnectorFacade.updateApiConnector(1L, null, null, SPECIFICATION, 3);

        assertThat(updatedApiConnector.getName()).isEqualTo("pet.store");
        assertThat(updatedApiConnector.getIcon()).isEqualTo("<old-svg/>");
        assertThat(updatedApiConnector.getDefinition()).isEqualTo(newDefinition);
        assertThat(updatedApiConnector.getSpecification()).isEqualTo(newSpecification);
    }

    @Test
    void testUpdateApiConnectorRejectsAStaleVersion() {
        when(apiConnectorService.getApiConnector(1L)).thenReturn(createApiConnector(1L));

        assertThatThrownBy(() -> apiConnectorFacade.updateApiConnector(1L, null, null, SPECIFICATION, 2))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("modified by someone else");

        verify(apiConnectorService, never()).update(any());
    }

    @Test
    void testUpdateApiConnectorReportsAConcurrentChangeAndRemovesTheNewFiles() {
        ApiConnector apiConnector = createApiConnector(1L);

        when(apiConnectorService.getApiConnector(1L)).thenReturn(apiConnector);
        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(apiConnector));
        when(apiConnectorService.update(any())).thenThrow(new OptimisticLockingFailureException("stale"));

        assertThatThrownBy(() -> apiConnectorFacade.updateApiConnector(1L, null, null, SPECIFICATION, 3))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("modified by someone else");

        verify(apiConnectorFileStorage).deleteApiConnectorDefinition(newDefinition);
        verify(apiConnectorFileStorage).deleteApiConnectorSpecification(newSpecification);
        verify(apiConnectorFileStorage, never()).deleteApiConnectorDefinition(oldDefinition);
        verify(apiConnectorFileStorage, never()).deleteApiConnectorSpecification(oldSpecification);
    }

    @Test
    void testUpdateApiConnectorDetailsKeepsTheFilesWhenTheNameIsUnchanged() {
        when(apiConnectorService.getApiConnector(1L)).thenReturn(createApiConnector(1L));

        ApiConnector updatedApiConnector = apiConnectorFacade.updateApiConnector(
            1L, "pet.store", "Pets", null, null, 3);

        assertThat(updatedApiConnector.getTitle()).isEqualTo("Pets");
        assertThat(updatedApiConnector.getIcon()).isEqualTo("<old-svg/>");
        assertThat(updatedApiConnector.getVersion()).isEqualTo(3);
        assertThat(updatedApiConnector.getDefinition()).isEqualTo(oldDefinition);

        verify(apiConnectorFileStorage, never()).storeApiConnectorDefinition(anyString(), anyString());
        verify(apiConnectorFileStorage, never()).deleteApiConnectorDefinition(any());
    }

    @Test
    void testUpdateApiConnectorDetailsRegeneratesTheDefinitionOnRename() {
        when(apiConnectorService.getApiConnector(1L)).thenReturn(createApiConnector(1L));
        when(apiConnectorFileStorage.readApiConnectorSpecification(oldSpecification)).thenReturn(SPECIFICATION);

        ApiConnector updatedApiConnector = apiConnectorFacade.updateApiConnector(
            1L, "pet-shop", "Pet Shop", null, null, null);

        assertThat(updatedApiConnector.getName()).isEqualTo("pet.shop");
        assertThat(updatedApiConnector.getTitle()).isEqualTo("Pet Shop");
        assertThat(updatedApiConnector.getDefinition()).isEqualTo(newDefinition);

        verify(apiConnectorFileStorage).deleteApiConnectorDefinition(oldDefinition);
        verify(apiConnectorFileStorage).deleteApiConnectorSpecification(oldSpecification);
    }

    @Test
    void testUpdateApiConnectorDetailsRejectsAStaleVersion() {
        when(apiConnectorService.getApiConnector(1L)).thenReturn(createApiConnector(1L));

        assertThatThrownBy(() -> apiConnectorFacade.updateApiConnector(1L, null, "Pets", null, null, 2))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("modified by someone else");

        verify(apiConnectorService, never()).update(any());
    }

    @Test
    void testUpdateApiConnectorRejectsAnInvalidSpecification() {
        ApiConnector apiConnector = createApiConnector(1L);

        when(apiConnectorService.getApiConnector(1L)).thenReturn(apiConnector);
        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(apiConnector));

        assertThatThrownBy(() -> apiConnectorFacade.updateApiConnector(1L, null, null, "openapi: 3.0.0", 3))
            .isInstanceOf(ConfigurationException.class);

        verify(apiConnectorService, never()).update(any());
        verifyNoInteractions(apiConnectorFileStorage);
    }

    @Test
    void testWritesRejectANonAdmin() {
        authenticate("ROLE_USER");

        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector("pets", null, SPECIFICATION))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.generateFromDocumentation("pets", DOCUMENTATION_URL))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.importOpenApiSpecification("pets", SPECIFICATION, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.startGenerateFromDocumentationPreview(DOCUMENTATION_URL, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.updateApiConnector(1L, null, null, SPECIFICATION, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.updateApiConnector(1L, null, null, null, null, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector(createApiConnector(1L)))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.deleteApiConnector(1L))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.enableApiConnector(1L, true))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.cancelGenerationJob("job-1"))
            .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(
            apiConnectorService, apiConnectorGenerationJobFacade, apiConnectorGenerationJobService,
            apiConnectorAiService);
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", "password", authority));

        SecurityContextHolder.setContext(securityContext);
    }

    private static Set<Path> getTemporarySpecificationFiles() throws IOException {
        Set<Path> temporaryFiles = new HashSet<>();

        try (DirectoryStream<Path> directoryStream = Files.newDirectoryStream(
            Path.of(System.getProperty("java.io.tmpdir")), "open_api_specification*.yaml")) {

            for (Path path : directoryStream) {
                temporaryFiles.add(path);
            }
        }

        return temporaryFiles;
    }

    private ApiConnector createApiConnector(long id) {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setConnectorVersion(1);
        apiConnector.setDefinition(oldDefinition);
        apiConnector.setIcon("<old-svg/>");
        apiConnector.setId(id);
        apiConnector.setName("pet.store");
        apiConnector.setSpecification(oldSpecification);
        apiConnector.setVersion(3);

        return apiConnector;
    }

    private static ApiConnectorFacade secure(ApiConnectorFacade apiConnectorFacade) {
        ProxyFactory proxyFactory = new ProxyFactory(apiConnectorFacade);

        proxyFactory.addAdvice(AuthorizationManagerBeforeMethodInterceptor.preAuthorize());

        return (ApiConnectorFacade) proxyFactory.getProxy();
    }
}
