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
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.apiconnector.configuration.config.ApiConnectorIntTestConfiguration;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorEndpoint;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorGenerationJob;
import com.bytechef.ee.platform.apiconnector.configuration.dto.ApiConnectorDTO;
import com.bytechef.ee.platform.apiconnector.configuration.dto.EndpointDefinitionDTO;
import com.bytechef.ee.platform.apiconnector.configuration.dto.GenerateSpecificationRequestDTO;
import com.bytechef.ee.platform.apiconnector.configuration.repository.ApiConnectorRepository;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorAiService;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorGenerationJobService;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.ee.platform.apiconnector.configuration.service.OpenApiSpecificationGenerator;
import com.bytechef.ee.platform.apiconnector.file.storage.ApiConnectorFileStorage;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.service.FileStorageService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import({
    ApiConnectorGenerationJobFacadeImpl.class, PostgreSQLContainerConfiguration.class
})
@SpringBootTest(
    classes = ApiConnectorIntTestConfiguration.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.edition=ee"
    })
class ApiConnectorFacadeIntTest {

    private static final String DEFINITIONS_DIRECTORY = "api_connectors/definitions";
    private static final String DOCUMENTATION_URL = "https://docs.example.com";
    private static final String SPECIFICATIONS_DIRECTORY = "api_connectors/specifications";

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

    @Autowired
    private ApiConnectorFacade apiConnectorFacade;

    @MockitoBean
    private ApiConnectorAiService apiConnectorAiService;

    @MockitoSpyBean
    private ApiConnectorFileStorage apiConnectorFileStorage;

    @MockitoSpyBean
    private ApiConnectorGenerationJobService apiConnectorGenerationJobService;

    @Autowired
    private ApiConnectorRepository apiConnectorRepository;

    @MockitoSpyBean
    private ApiConnectorService apiConnectorService;

    @Autowired
    private FileStorageService fileStorageService;

    @Autowired
    private OpenApiSpecificationGenerator openApiSpecificationGenerator;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @BeforeEach
    void beforeEach() {
        authenticate(AuthorityConstants.ADMIN);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        apiConnectorRepository.deleteAll();

        for (String directory : Set.of(DEFINITIONS_DIRECTORY, SPECIFICATIONS_DIRECTORY)) {
            for (FileEntry fileEntry : fileStorageService.getFileEntries(directory)) {
                fileStorageService.deleteFile(directory, fileEntry);
            }
        }
    }

    @Test
    void testCreateApiConnectorStoresTheSpecificationAndItsDefinition() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", "<svg/>", SPECIFICATION);

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(storedApiConnector.getName()).isEqualTo("pet.store");
        assertThat(storedApiConnector.getTitle()).isEqualTo("Pet Store");
        assertThat(storedApiConnector.getDescription()).isEqualTo("Manages pets.");
        assertThat(storedApiConnector.getIcon()).isEqualTo("<svg/>");
        assertThat(storedApiConnector.getEnabled()).isFalse();
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(storedApiConnector.getDefinition()
            .getUrl());
        assertThat(apiConnectorFileStorage.readApiConnectorSpecification(storedApiConnector.getSpecification()))
            .isEqualTo(SPECIFICATION);

        String definition = apiConnectorFileStorage.readApiConnectorDefinition(storedApiConnector.getDefinition());

        Map<String, ?> definitionMap = JsonUtils.readMap(definition);

        assertThat(definitionMap.get("name")).isEqualTo("pet.store");
        assertThat(definitionMap.get("title")).isEqualTo("Pet Store");
        assertThat(definition).contains("listPets");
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

        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, specification);

        assertThat(apiConnectorFileStorage.readApiConnectorDefinition(apiConnector.getDefinition()))
            .contains("listPets");
    }

    @Test
    void testCreateApiConnectorRejectsATakenName() {
        apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("already exists");

        assertThat(apiConnectorRepository.count()).isEqualTo(1);
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).hasSize(1);
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "pet_store", "pet-store"
    })
    void testCreateApiConnectorTurnsHyphensAndUnderscoresIntoDots(String name) {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector(name, null, SPECIFICATION);

        assertThat(getStoredApiConnector(apiConnector.getId()).getName()).isEqualTo("pet.store");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "../../etc/passwd", "a/b", "a\\b", "..", " ", "-lead", "trail-"
    })
    void testCreateApiConnectorRejectsAnUnsafeName(String name) {
        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector(name, null, SPECIFICATION))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("Invalid API connector name");

        assertThat(apiConnectorRepository.count()).isZero();
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).isEmpty();
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).isEmpty();
    }

    @Test
    void testCreateApiConnectorRemovesTheStoredFilesWhenTheSaveFails() {
        doThrow(new IllegalStateException("duplicate name"))
            .when(apiConnectorService)
            .create(any());

        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("duplicate name");

        assertThat(apiConnectorRepository.count()).isZero();
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).isEmpty();
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).isEmpty();
    }

    @Test
    void testCreateDeletesTheStoredDefinitionWhenStoringTheSpecificationFails() {
        doThrow(new IllegalStateException("Storage unavailable"))
            .when(apiConnectorFileStorage)
            .storeApiConnectorSpecification(anyString(), anyString());

        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Storage unavailable");

        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).isEmpty();
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).isEmpty();
        assertThat(apiConnectorRepository.count()).isZero();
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
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        apiConnectorFacade.deleteApiConnector(apiConnector.getId());

        assertThat(apiConnectorRepository.count()).isZero();
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).isEmpty();
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).isEmpty();
    }

    @Test
    void testGetApiConnectorsReadsTheCurrentFilesWhenAConnectorIsUpdatedMeanwhile() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        ApiConnector staleApiConnector = getStoredApiConnector(apiConnector.getId());

        apiConnectorFacade.updateApiConnector(
            apiConnector.getId(), null, null, SPECIFICATION.replace("listPets", "findPets"),
            getStoredVersion(apiConnector.getId()));

        doReturn(List.of(staleApiConnector))
            .when(apiConnectorService)
            .getApiConnectors();
        doReturn(staleApiConnector)
            .when(apiConnectorService)
            .getApiConnector(apiConnector.getId());

        assertThat(apiConnectorFacade.getApiConnectors())
            .singleElement()
            .satisfies(apiConnectorDTO -> assertThat(apiConnectorDTO.specification()).contains("findPets"));

        ApiConnectorDTO apiConnectorDTO = apiConnectorFacade.getApiConnector(apiConnector.getId());

        assertThat(apiConnectorDTO.definition()).contains("findPets");
    }

    @Test
    void testGetApiConnectorsSkipsAConnectorDeletedMeanwhile() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        ApiConnector staleApiConnector = getStoredApiConnector(apiConnector.getId());

        apiConnectorFacade.deleteApiConnector(apiConnector.getId());

        doReturn(List.of(staleApiConnector))
            .when(apiConnectorService)
            .getApiConnectors();

        assertThat(apiConnectorFacade.getApiConnectors()).isEmpty();
    }

    @Test
    void testGetApiConnectorsFailsWhenTheCurrentFileCannotBeRead() {
        apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        doThrow(new IllegalStateException("Storage unavailable"))
            .when(apiConnectorFileStorage)
            .readApiConnectorSpecification(any());

        assertThatThrownBy(() -> apiConnectorFacade.getApiConnectors())
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Storage unavailable");
    }

    @Test
    void testFileCleanupWaitsForTheTransactionOutcome() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        FileEntry definition = apiConnector.getDefinition();
        FileEntry specification = apiConnector.getSpecification();

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            apiConnectorFacade.updateApiConnector(
                apiConnector.getId(), null, null, SPECIFICATION, getStoredVersion(apiConnector.getId()));

            assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).hasSize(2)
                .contains(definition.getUrl());
            assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).hasSize(2)
                .contains(specification.getUrl());

            transactionStatus.setRollbackOnly();
        });

        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(definition.getUrl());
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).containsExactly(specification.getUrl());
        assertThat(getStoredApiConnector(apiConnector.getId()).getDefinition()).isEqualTo(definition);
    }

    @Test
    void testFileCleanupDeletesTheReplacedFilesAfterTheCommit() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        FileEntry definition = apiConnector.getDefinition();

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            apiConnectorFacade.updateApiConnector(
                apiConnector.getId(), null, null, SPECIFICATION, getStoredVersion(apiConnector.getId()));

            assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).hasSize(2)
                .contains(definition.getUrl());
        });

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(storedApiConnector.getDefinition()
            .getUrl());
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).containsExactly(storedApiConnector.getSpecification()
            .getUrl());
        assertThat(storedApiConnector.getDefinition()).isNotEqualTo(definition);
    }

    @Test
    void testGenerateSpecificationBuildsTheOpenApiDocument() {
        String specification = apiConnectorFacade.generateSpecification(
            new GenerateSpecificationRequestDTO(
                "Pet Store", "https://api.example.com",
                List.of(
                    new EndpointDefinitionDTO(
                        "/pets", "GET", "listPets", "List pets", null, List.of(), null, List.of()))));

        assertThat(specification).contains("title: Pet Store", "https://api.example.com", "/pets", "listPets");
    }

    @Test
    void testImportOpenApiSpecificationReplacesAnExistingConnector() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        apiConnectorFacade.importOpenApiSpecification(
            "pet-store", "<svg/>", SPECIFICATION.replace("Manages pets.", "Manages all pets."),
            getStoredVersion(apiConnector.getId()));

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(apiConnectorRepository.count()).isEqualTo(1);
        assertThat(storedApiConnector.getDescription()).isEqualTo("Manages all pets.");
        assertThat(storedApiConnector.getIcon()).isEqualTo("<svg/>");
        assertThat(storedApiConnector.getDefinition()).isNotEqualTo(apiConnector.getDefinition());
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(storedApiConnector.getDefinition()
            .getUrl());
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).containsExactly(storedApiConnector.getSpecification()
            .getUrl());
    }

    @Test
    void testImportOpenApiSpecificationStoresTheIcon() {
        ApiConnector apiConnector = apiConnectorFacade.importOpenApiSpecification(
            "pet-store", "<svg/>", SPECIFICATION, null);

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(storedApiConnector.getIcon()).isEqualTo("<svg/>");
    }

    @Test
    void testImportOpenApiSpecificationKeepsTheIconWhenNoneIsGiven() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", "<svg/>", SPECIFICATION);

        apiConnectorFacade.importOpenApiSpecification(
            "pet-store", null, SPECIFICATION, getStoredVersion(apiConnector.getId()));

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(storedApiConnector.getIcon()).isEqualTo("<svg/>");
    }

    @Test
    void testImportOpenApiSpecificationWithoutAVersionRejectsAnExistingName() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        assertThatThrownBy(
            () -> apiConnectorFacade.importOpenApiSpecification(
                "Pet_Store", null, SPECIFICATION.replace("Manages pets.", "Other."), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "An API connector named 'pet.store' already exists. To replace its specification, use Edit " +
                            "on that connector");

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(storedApiConnector.getDescription()).isEqualTo("Manages pets.");
        assertThat(storedApiConnector.getDefinition()).isEqualTo(apiConnector.getDefinition());
    }

    @Test
    void testImportOpenApiSpecificationRejectsAStaleVersion() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        int staleVersion = getStoredVersion(apiConnector.getId()) + 1;

        assertThatThrownBy(
            () -> apiConnectorFacade.importOpenApiSpecification("pet-store", null, SPECIFICATION, staleVersion))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("modified by someone else");

        assertThat(getStoredApiConnector(apiConnector.getId()).getDefinition())
            .isEqualTo(apiConnector.getDefinition());
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(apiConnector.getDefinition()
            .getUrl());
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).containsExactly(apiConnector.getSpecification()
            .getUrl());
    }

    @Test
    void testImportOpenApiSpecificationRejectsAVersionForADeletedConnector() {
        assertThatThrownBy(() -> apiConnectorFacade.importOpenApiSpecification("pet-store", null, SPECIFICATION, 3))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("modified by someone else");

        assertThat(apiConnectorRepository.count()).isZero();
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).isEmpty();
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).isEmpty();
    }

    @Test
    void testStartGenerateFromDocumentationPreviewFailsWhenTheModelReturnsNoOpenApiDocument() {
        when(apiConnectorAiService.fetchDocumentation(DOCUMENTATION_URL)).thenReturn("Pet documentation");
        when(apiConnectorAiService.generateOpenApiSpecificationFromContent("Pet documentation", null))
            .thenReturn("I could not find an API on this page.");

        ApiConnectorGenerationJob apiConnectorGenerationJob = apiConnectorFacade.startGenerateFromDocumentationPreview(
            DOCUMENTATION_URL, null);

        ApiConnectorGenerationJob storedGenerationJob = apiConnectorFacade.fetchGenerationJob(
            apiConnectorGenerationJob.getId())
            .orElseThrow();

        assertThat(storedGenerationJob.getStatus()).isEqualTo(ApiConnectorGenerationJob.Status.FAILED);
        assertThat(storedGenerationJob.getErrorMessage())
            .startsWith("The AI model did not return a usable OpenAPI document.");
    }

    @Test
    void testStartGenerateFromDocumentationPreviewStartsTheJob() {
        when(apiConnectorAiService.fetchDocumentation(DOCUMENTATION_URL)).thenReturn("Pet documentation");
        when(apiConnectorAiService.generateOpenApiSpecificationFromContent("Pet documentation", "Only pets"))
            .thenReturn(SPECIFICATION);

        ApiConnectorGenerationJob apiConnectorGenerationJob = apiConnectorFacade.startGenerateFromDocumentationPreview(
            DOCUMENTATION_URL, "Only pets");

        Optional<ApiConnectorGenerationJob> generationJobOptional = apiConnectorFacade.fetchGenerationJob(
            apiConnectorGenerationJob.getId());

        assertThat(generationJobOptional).hasValueSatisfying(generationJob -> {
            assertThat(generationJob.getDocumentationUrl()).isEqualTo(DOCUMENTATION_URL);
            assertThat(generationJob.getStatus()).isEqualTo(ApiConnectorGenerationJob.Status.COMPLETED);
            assertThat(generationJob.getSpecification()).isEqualTo(SPECIFICATION);
        });
    }

    @Test
    void testStartGenerateFromDocumentationPreviewRequiresTheAiService() {
        ApiConnectorFacade apiConnectorFacadeWithoutAi = new ApiConnectorFacadeImpl(
            apiConnectorFileStorage, null, apiConnectorGenerationJobService, apiConnectorService,
            openApiSpecificationGenerator);

        assertThatThrownBy(
            () -> apiConnectorFacadeWithoutAi.startGenerateFromDocumentationPreview(DOCUMENTATION_URL, null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("AI service is not configured");

        verifyNoInteractions(apiConnectorGenerationJobService);
    }

    @Test
    void testUpdateApiConnectorKeepsTheNameAndIconWhenOmitted() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", "<old-svg/>", SPECIFICATION);

        apiConnectorFacade.updateApiConnector(
            apiConnector.getId(), null, null, SPECIFICATION, getStoredVersion(apiConnector.getId()));

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(storedApiConnector.getName()).isEqualTo("pet.store");
        assertThat(storedApiConnector.getIcon()).isEqualTo("<old-svg/>");
        assertThat(storedApiConnector.getDefinition()).isNotEqualTo(apiConnector.getDefinition());
        assertThat(storedApiConnector.getSpecification()).isNotEqualTo(apiConnector.getSpecification());
    }

    @Test
    void testUpdateApiConnectorRejectsAStaleVersion() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        int staleVersion = getStoredVersion(apiConnector.getId()) + 1;

        assertThatThrownBy(
            () -> apiConnectorFacade.updateApiConnector(apiConnector.getId(), null, null, SPECIFICATION, staleVersion))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("modified by someone else");

        assertThat(getStoredApiConnector(apiConnector.getId()).getDefinition())
            .isEqualTo(apiConnector.getDefinition());
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(apiConnector.getDefinition()
            .getUrl());
    }

    @Test
    void testUpdateApiConnectorReportsAConcurrentChangeAndRemovesTheNewFiles() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        doThrow(new OptimisticLockingFailureException("stale"))
            .when(apiConnectorService)
            .update(any());

        assertThatThrownBy(
            () -> apiConnectorFacade.updateApiConnector(
                apiConnector.getId(), null, null, SPECIFICATION, getStoredVersion(apiConnector.getId())))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("modified by someone else");

        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(apiConnector.getDefinition()
            .getUrl());
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).containsExactly(apiConnector.getSpecification()
            .getUrl());
    }

    @Test
    void testUpdateApiConnectorDetailsKeepsTheFilesWhenTheNameIsUnchanged() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", "<old-svg/>", SPECIFICATION);

        int version = getStoredVersion(apiConnector.getId());

        apiConnectorFacade.updateApiConnector(apiConnector.getId(), "pet.store", "Pets", null, null, version);

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(storedApiConnector.getTitle()).isEqualTo("Pets");
        assertThat(storedApiConnector.getIcon()).isEqualTo("<old-svg/>");
        assertThat(storedApiConnector.getVersion()).isEqualTo(version + 1);
        assertThat(storedApiConnector.getDefinition()).isEqualTo(apiConnector.getDefinition());
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(apiConnector.getDefinition()
            .getUrl());
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).containsExactly(apiConnector.getSpecification()
            .getUrl());
    }

    @Test
    void testUpdateApiConnectorDetailsRegeneratesTheDefinitionOnRename() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        apiConnectorFacade.updateApiConnector(apiConnector.getId(), "pet-shop", "Pet Shop", null, null, null);

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(storedApiConnector.getName()).isEqualTo("pet.shop");
        assertThat(storedApiConnector.getTitle()).isEqualTo("Pet Shop");
        assertThat(storedApiConnector.getDefinition()).isNotEqualTo(apiConnector.getDefinition());
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(storedApiConnector.getDefinition()
            .getUrl());
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).containsExactly(storedApiConnector.getSpecification()
            .getUrl());

        Map<String, ?> definitionMap = JsonUtils.readMap(
            apiConnectorFileStorage.readApiConnectorDefinition(storedApiConnector.getDefinition()));

        assertThat(definitionMap.get("name")).isEqualTo("pet.shop");
    }

    @Test
    void testUpdateApiConnectorDetailsRejectsAStaleVersion() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        int staleVersion = getStoredVersion(apiConnector.getId()) + 1;

        assertThatThrownBy(
            () -> apiConnectorFacade.updateApiConnector(apiConnector.getId(), null, "Pets", null, null, staleVersion))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("modified by someone else");

        assertThat(getStoredApiConnector(apiConnector.getId()).getTitle()).isEqualTo("Pet Store");
    }

    @Test
    void testUpdateApiConnectorRejectsAnInvalidSpecification() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        assertThatThrownBy(
            () -> apiConnectorFacade.updateApiConnector(
                apiConnector.getId(), null, null, "openapi: 3.0.0", getStoredVersion(apiConnector.getId())))
                    .isInstanceOf(ConfigurationException.class);

        assertThat(getStoredApiConnector(apiConnector.getId()).getDefinition())
            .isEqualTo(apiConnector.getDefinition());
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(apiConnector.getDefinition()
            .getUrl());
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).containsExactly(apiConnector.getSpecification()
            .getUrl());
    }

    @Test
    void testUpdateKeepsTheCurrentFilesAndDeletesTheNewDefinitionWhenStoringTheSpecificationFails() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        FileEntry definition = apiConnector.getDefinition();
        FileEntry specification = apiConnector.getSpecification();

        doThrow(new IllegalStateException("Storage unavailable"))
            .when(apiConnectorFileStorage)
            .storeApiConnectorSpecification(anyString(), anyString());

        assertThatThrownBy(
            () -> apiConnectorFacade.updateApiConnector(
                apiConnector.getId(), "pet-shop", null, SPECIFICATION, apiConnector.getVersion()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Storage unavailable");

        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(definition.getUrl());
        assertThat(getFileUrls(SPECIFICATIONS_DIRECTORY)).containsExactly(specification.getUrl());

        ApiConnector storedApiConnector = getStoredApiConnector(apiConnector.getId());

        assertThat(storedApiConnector.getName()).isEqualTo("pet.store");
        assertThat(storedApiConnector.getDefinition()).isEqualTo(definition);
    }

    @Test
    void testWritesRejectANonAdmin() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        long id = apiConnector.getId();

        authenticate("ROLE_USER");

        assertThatThrownBy(() -> apiConnectorFacade.createApiConnector("pets", null, SPECIFICATION))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> apiConnectorFacade.generateSpecification(
                new GenerateSpecificationRequestDTO("Pets", null, List.of())))
                    .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.importOpenApiSpecification("pets", null, SPECIFICATION, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.startGenerateFromDocumentationPreview(DOCUMENTATION_URL, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.updateApiConnector(id, "pets", null, SPECIFICATION, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.updateApiConnector(id, "pets", "Pets", null, null, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.deleteApiConnector(id))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.enableApiConnector(id, true))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.cancelGenerationJob("job-1"))
            .isInstanceOf(AccessDeniedException.class);

        ApiConnector storedApiConnector = getStoredApiConnector(id);

        assertThat(apiConnectorRepository.count()).isEqualTo(1);
        assertThat(storedApiConnector.getName()).isEqualTo("pet.store");
        assertThat(storedApiConnector.getEnabled()).isFalse();
        assertThat(storedApiConnector.getVersion()).isEqualTo(apiConnector.getVersion());
        assertThat(getFileUrls(DEFINITIONS_DIRECTORY)).containsExactly(apiConnector.getDefinition()
            .getUrl());

        verifyNoInteractions(apiConnectorAiService, apiConnectorGenerationJobService);
    }

    @Test
    void testReadsAllowAnAdmin() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);
        ApiConnectorGenerationJob apiConnectorGenerationJob = apiConnectorGenerationJobService.create(
            DOCUMENTATION_URL);

        ApiConnectorDTO apiConnectorDTO = apiConnectorFacade.getApiConnector(apiConnector.getId());

        assertThat(apiConnectorDTO.name()).isEqualTo("pet.store");
        assertThat(apiConnectorDTO.specification()).isEqualTo(SPECIFICATION);
        assertThat(apiConnectorDTO.definition()).contains("listPets");
        assertThat(apiConnectorDTO.endpoints()).extracting(ApiConnectorEndpoint::getName)
            .containsExactly("listPets");
        assertThat(apiConnectorFacade.getApiConnectors()).extracting(ApiConnectorDTO::id)
            .containsExactly(apiConnector.getId());
        assertThat(apiConnectorFacade.fetchGenerationJob(apiConnectorGenerationJob.getId()))
            .hasValueSatisfying(generationJob -> assertThat(generationJob.getId())
                .isEqualTo(apiConnectorGenerationJob.getId()));
    }

    @Test
    void testReadsRejectANonAdmin() {
        authenticate("ROLE_USER");

        assertThatThrownBy(() -> apiConnectorFacade.getApiConnectors())
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.getApiConnector(1L))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> apiConnectorFacade.fetchGenerationJob("job-1"))
            .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(apiConnectorService, apiConnectorGenerationJobService, apiConnectorFileStorage);
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", "password", authority));

        SecurityContextHolder.setContext(securityContext);
    }

    private List<String> getFileUrls(String directory) {
        return fileStorageService.getFileEntries(directory)
            .stream()
            .map(FileEntry::getUrl)
            .toList();
    }

    private ApiConnector getStoredApiConnector(long id) {
        return apiConnectorRepository.findById(id)
            .orElseThrow();
    }

    private int getStoredVersion(long id) {
        ApiConnector apiConnector = getStoredApiConnector(id);

        return apiConnector.getVersion();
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
}
