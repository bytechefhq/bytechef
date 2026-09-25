/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.facade;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.ee.platform.apiconnector.configuration.audit.ApiConnectorAuditEvents;
import com.bytechef.ee.platform.apiconnector.configuration.audit.ApiConnectorAuditMapper;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorEndpoint;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorEndpoint.HttpMethod;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorGenerationJob;
import com.bytechef.ee.platform.apiconnector.configuration.dto.ApiConnectorDTO;
import com.bytechef.ee.platform.apiconnector.configuration.dto.GenerateSpecificationRequestDTO;
import com.bytechef.ee.platform.apiconnector.configuration.exception.ApiConnectorErrorType;
import com.bytechef.ee.platform.apiconnector.configuration.generator.OpenApiGenerator;
import com.bytechef.ee.platform.apiconnector.configuration.generator.OpenApiSpecificationValidator;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorGenerationJobService;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.ee.platform.apiconnector.configuration.service.OpenApiSpecificationGenerator;
import com.bytechef.ee.platform.apiconnector.configuration.util.ApiConnectorUtils;
import com.bytechef.ee.platform.apiconnector.file.storage.ApiConnectorFileStorage;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.parser.OpenAPIParser;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ApiConnectorFacadeImpl implements ApiConnectorFacade {

    private static final Logger log = LoggerFactory.getLogger(ApiConnectorFacadeImpl.class);

    private static final int CONNECTOR_VERSION = 1;
    private static final String GENERATED_COMPONENT_NAME = "connector";

    private final ApiConnectorFileStorage apiConnectorFileStorage;
    private final ApiConnectorGenerationJobFacade apiConnectorGenerationJobFacade;
    private final ApiConnectorGenerationJobService apiConnectorGenerationJobService;
    private final ApiConnectorService apiConnectorService;
    private final OpenApiSpecificationGenerator openApiSpecificationGenerator;

    @SuppressFBWarnings("EI")
    public ApiConnectorFacadeImpl(
        ApiConnectorFileStorage apiConnectorFileStorage,
        @Nullable ApiConnectorGenerationJobFacade apiConnectorGenerationJobFacade,
        ApiConnectorGenerationJobService apiConnectorGenerationJobService,
        ApiConnectorService apiConnectorService, OpenApiSpecificationGenerator openApiSpecificationGenerator) {

        this.apiConnectorFileStorage = apiConnectorFileStorage;
        this.apiConnectorGenerationJobFacade = apiConnectorGenerationJobFacade;
        this.apiConnectorGenerationJobService = apiConnectorGenerationJobService;
        this.apiConnectorService = apiConnectorService;
        this.openApiSpecificationGenerator = openApiSpecificationGenerator;
    }

    @Override
    @Audited(
        event = ApiConnectorAuditEvents.API_CONNECTOR_GENERATION_JOB_CANCELLED, mapper = ApiConnectorAuditMapper.class,
        data = {
            @AuditData(key = "jobId", value = "#jobId")
        })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public boolean cancelGenerationJob(String jobId) {
        return apiConnectorGenerationJobService.requestCancellation(jobId);
    }

    @Override
    @Audited(event = ApiConnectorAuditEvents.API_CONNECTOR_CREATED, data = {
        @AuditData(key = "apiConnectorId", value = "#result?.id"),
        @AuditData(key = "name", value = "#result?.name")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ApiConnector createApiConnector(String name, @Nullable String icon, String specification) {
        String componentName = convertComponentName(name);

        validateComponentNameAvailable(null, componentName);

        ApiConnector apiConnector = new ApiConnector();

        applySpecification(apiConnector, componentName, icon, specification);

        return saveApiConnector(apiConnector, null, null, apiConnectorService::create);
    }

    @Override
    @Audited(
        event = ApiConnectorAuditEvents.API_CONNECTOR_DELETED,
        data = @AuditData(key = "apiConnectorId", value = "#id"))
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void deleteApiConnector(long id) {
        ApiConnector apiConnector = apiConnectorService.getApiConnector(id);

        FileEntry definition = apiConnector.getDefinition();
        FileEntry specification = apiConnector.getSpecification();

        executeWithFileCleanup(
            () -> {
                apiConnectorService.delete(id);

                return apiConnector;
            },
            () -> {
                deleteFileEntry(definition, null, apiConnectorFileStorage::deleteApiConnectorDefinition);
                deleteFileEntry(specification, null, apiConnectorFileStorage::deleteApiConnectorSpecification);
            },
            () -> {});
    }

    @Override
    @Audited(event = ApiConnectorAuditEvents.API_CONNECTOR_ENABLED_UPDATED, data = {
        @AuditData(key = "apiConnectorId", value = "#id"),
        @AuditData(key = "enabled", value = "#enable")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ApiConnector enableApiConnector(long id, boolean enable) {
        return apiConnectorService.enableApiConnector(id, enable);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Optional<ApiConnectorGenerationJob> fetchGenerationJob(String jobId) {
        return apiConnectorGenerationJobService.get(jobId);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public String generateSpecification(GenerateSpecificationRequestDTO generateSpecificationRequestDTO) {
        return openApiSpecificationGenerator.generate(generateSpecificationRequestDTO);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ApiConnectorDTO getApiConnector(long id) {
        ApiConnector apiConnector = apiConnectorService.getApiConnector(id);

        return OptionalUtils.get(
            ApiConnectorUtils.readFiles(apiConnector, apiConnectorService, this::toApiConnectorDTO),
            "API connector %s was deleted".formatted(id));
    }

    @Override
    @Audited(event = ApiConnectorAuditEvents.API_CONNECTOR_IMPORTED, data = {
        @AuditData(key = "apiConnectorId", value = "#result?.id"),
        @AuditData(key = "name", value = "#result?.name")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ApiConnector importOpenApiSpecification(
        String name, @Nullable String icon, String specification, @Nullable Integer version) {

        String componentName = convertComponentName(name);

        Optional<ApiConnector> apiConnectorOptional = apiConnectorService.fetchApiConnector(
            componentName, CONNECTOR_VERSION);

        if (version == null && apiConnectorOptional.isPresent()) {
            throw new ConfigurationException(
                ("An API connector named '%s' already exists. To replace its specification, use Edit on that " +
                    "connector").formatted(componentName),
                ApiConnectorErrorType.API_CONNECTOR_NAME_ALREADY_EXISTS);
        }

        if (apiConnectorOptional.isPresent()) {
            ApiConnector apiConnector = apiConnectorOptional.get();

            validateVersion(apiConnector, version);

            return replaceSpecification(apiConnector, componentName, icon, specification);
        }

        if (version != null) {
            throw createVersionConflictException();
        }

        ApiConnector apiConnector = new ApiConnector();

        applySpecification(apiConnector, componentName, icon, specification);

        return saveApiConnector(apiConnector, null, null, apiConnectorService::create);
    }

    @Override
    @Audited(event = ApiConnectorAuditEvents.API_CONNECTOR_GENERATION_JOB_STARTED, data = {
        @AuditData(key = "jobId", value = "#result?.id")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ApiConnectorGenerationJob startGenerateFromDocumentationPreview(
        String documentationUrl, @Nullable String userPrompt) {

        if (apiConnectorGenerationJobFacade == null) {
            throw createAiServiceNotConfiguredException();
        }

        ApiConnectorGenerationJob apiConnectorGenerationJob = apiConnectorGenerationJobService.create(
            documentationUrl);

        apiConnectorGenerationJobFacade.generateOpenApiSpecificationAsync(
            apiConnectorGenerationJob.getId(), documentationUrl, userPrompt);

        return apiConnectorGenerationJob;
    }

    @Override
    @Audited(event = ApiConnectorAuditEvents.API_CONNECTOR_UPDATED, data = {
        @AuditData(key = "apiConnectorId", value = "#id"),
        @AuditData(key = "name", value = "#result?.name")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ApiConnector updateApiConnector(
        long id, @Nullable String name, @Nullable String title, @Nullable String description, @Nullable String icon,
        @Nullable Integer version) {

        ApiConnector apiConnector = apiConnectorService.getApiConnector(id);

        validateVersion(apiConnector, version);

        FileEntry oldDefinition = apiConnector.getDefinition();
        FileEntry oldSpecification = apiConnector.getSpecification();

        String newDescription = description == null ? apiConnector.getDescription() : description;
        String newIcon = icon == null ? apiConnector.getIcon() : icon;
        String newTitle = title == null ? apiConnector.getTitle() : title;

        String componentName = name == null ? apiConnector.getName() : convertComponentName(name);

        if (!componentName.equals(apiConnector.getName())) {
            validateComponentNameAvailable(id, componentName);

            applySpecification(
                apiConnector, componentName, null,
                apiConnectorFileStorage.readApiConnectorSpecification(oldSpecification));
        }

        apiConnector.setDescription(newDescription);
        apiConnector.setIcon(newIcon);
        apiConnector.setTitle(newTitle);

        return saveApiConnector(apiConnector, oldDefinition, oldSpecification, apiConnectorService::update);
    }

    @Override
    @Audited(event = ApiConnectorAuditEvents.API_CONNECTOR_UPDATED, data = {
        @AuditData(key = "apiConnectorId", value = "#id"),
        @AuditData(key = "name", value = "#result?.name")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ApiConnector updateApiConnector(
        long id, @Nullable String name, @Nullable String icon, String specification, @Nullable Integer version) {

        ApiConnector apiConnector = apiConnectorService.getApiConnector(id);

        validateVersion(apiConnector, version);

        String componentName = name == null ? apiConnector.getName() : convertComponentName(name);

        validateComponentNameAvailable(id, componentName);

        return replaceSpecification(apiConnector, componentName, icon, specification);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public List<ApiConnectorDTO> getApiConnectors() {
        return apiConnectorService.getApiConnectors()
            .stream()
            .map(apiConnector -> ApiConnectorUtils.readFiles(
                apiConnector, apiConnectorService, this::toApiConnectorDTO))
            .flatMap(Optional::stream)
            .toList();
    }

    private void applySpecification(
        ApiConnector apiConnector, String name, @Nullable String icon, String specification) {

        OpenApiSpecificationValidator.validate(specification);

        Path openApiSpecificationPath;

        try {
            openApiSpecificationPath = Files.createTempFile("open_api_specification", ".yaml");
        } catch (IOException e) {
            throw new ConfigurationException(e.getMessage(), ApiConnectorErrorType.INVALID_API_CONNECTOR_DEFINITION);
        }

        OpenAPI openAPI;
        String title;
        String definition;

        try {
            try {
                Files.writeString(openApiSpecificationPath, specification);
            } catch (IOException e) {
                throw new ConfigurationException(
                    e.getMessage(), ApiConnectorErrorType.INVALID_API_CONNECTOR_DEFINITION);
            }

            openAPI = parseOpenAPIFile(openApiSpecificationPath.toString());

            title = getTitle(name, openAPI.getInfo());

            try {
                definition = generateDefinition(name, title, openApiSpecificationPath);
            } catch (Exception e) {
                throw new ConfigurationException(
                    e.getMessage(), ApiConnectorErrorType.INVALID_API_CONNECTOR_DEFINITION);
            }
        } finally {
            deleteTempFile(openApiSpecificationPath);
        }

        FileEntry definitionFileEntry = apiConnectorFileStorage.storeApiConnectorDefinition(
            "definition.json", definition);
        FileEntry specificationFileEntry;

        try {
            specificationFileEntry = apiConnectorFileStorage.storeApiConnectorSpecification(
                "specification.yaml", specification);
        } catch (RuntimeException exception) {
            deleteFileEntry(definitionFileEntry, null, apiConnectorFileStorage::deleteApiConnectorDefinition);

            throw exception;
        }

        apiConnector.setConnectorVersion(CONNECTOR_VERSION);
        apiConnector.setDefinition(definitionFileEntry);
        apiConnector.setDescription(getDescription(openAPI.getInfo()));
        apiConnector.setName(name);
        apiConnector.setSpecification(specificationFileEntry);
        apiConnector.setTitle(title);

        if (icon != null) {
            apiConnector.setIcon(icon);
        }
    }

    private static ConfigurationException createAiServiceNotConfiguredException() {
        return new ConfigurationException(
            "AI service is not configured. Please configure bytechef.ai.copilot settings.",
            ApiConnectorErrorType.INVALID_API_CONNECTOR_DEFINITION);
    }

    private static ConfigurationException createVersionConflictException() {
        return new ConfigurationException(
            "The API connector was modified by someone else; reload it and reapply the changes",
            ApiConnectorErrorType.API_CONNECTOR_VERSION_CONFLICT);
    }

    private void deleteFileEntry(
        @Nullable FileEntry fileEntry, @Nullable FileEntry keptFileEntry, Consumer<FileEntry> deleteConsumer) {

        if (fileEntry == null ||
            (keptFileEntry != null && Objects.equals(fileEntry.getUrl(), keptFileEntry.getUrl()))) {

            return;
        }

        try {
            deleteConsumer.accept(fileEntry);
        } catch (RuntimeException exception) {
            log.warn("Failed to delete API connector file {}", fileEntry.getName(), exception);
        }
    }

    private static void deleteTempFile(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            log.warn("Failed to delete temporary file {}", path, exception);
        }
    }

    private static <T> T executeWithFileCleanup(
        Supplier<T> operation, Runnable commitCleanup, Runnable rollbackCleanup) {

        TransactionSynchronizationManager.registerSynchronization(
            new FileCleanupSynchronization(commitCleanup, rollbackCleanup));

        return operation.get();
    }

    private static String generateDefinition(String name, String title, Path openApiSpecificationPath)
        throws Exception {

        String definition = OpenApiGenerator.generate(GENERATED_COMPONENT_NAME, openApiSpecificationPath);

        ObjectNode definitionNode = (ObjectNode) JsonUtils.readTree(definition);

        definitionNode.put("name", name);
        definitionNode.put("title", title);

        return JsonUtils.write(definitionNode);
    }

    private ApiConnector replaceSpecification(
        ApiConnector apiConnector, String name, @Nullable String icon, String specification) {

        FileEntry oldDefinition = apiConnector.getDefinition();
        FileEntry oldSpecification = apiConnector.getSpecification();

        applySpecification(apiConnector, name, icon, specification);

        return saveApiConnector(apiConnector, oldDefinition, oldSpecification, apiConnectorService::update);
    }

    private ApiConnector saveApiConnector(
        ApiConnector apiConnector, @Nullable FileEntry oldDefinition, @Nullable FileEntry oldSpecification,
        Function<ApiConnector, ApiConnector> saveFunction) {

        FileEntry newDefinition = apiConnector.getDefinition();
        FileEntry newSpecification = apiConnector.getSpecification();

        return executeWithFileCleanup(
            () -> {
                try {
                    return saveFunction.apply(apiConnector);
                } catch (OptimisticLockingFailureException exception) {
                    throw createVersionConflictException();
                }
            },
            () -> {
                deleteFileEntry(oldDefinition, newDefinition, apiConnectorFileStorage::deleteApiConnectorDefinition);
                deleteFileEntry(
                    oldSpecification, newSpecification, apiConnectorFileStorage::deleteApiConnectorSpecification);
            },
            () -> {
                deleteFileEntry(newDefinition, oldDefinition, apiConnectorFileStorage::deleteApiConnectorDefinition);
                deleteFileEntry(
                    newSpecification, oldSpecification, apiConnectorFileStorage::deleteApiConnectorSpecification);
            });
    }

    private static void validateComponentName(String componentName) {
        if (StringUtils.isBlank(componentName) || !componentName.matches("[a-z0-9.]+") ||
            componentName.contains("..") || StringUtils.startsWith(componentName, ".") ||
            StringUtils.endsWith(componentName, ".")) {

            throw new ConfigurationException(
                "Invalid API connector name; only letters, digits, spaces, hyphens, underscores and dots are allowed",
                ApiConnectorErrorType.INVALID_API_CONNECTOR_DEFINITION);
        }
    }

    private void validateComponentNameAvailable(@Nullable Long id, String componentName) {
        Optional<ApiConnector> apiConnectorOptional = apiConnectorService.fetchApiConnector(
            componentName, CONNECTOR_VERSION);

        if (apiConnectorOptional.isEmpty()) {
            return;
        }

        ApiConnector apiConnector = apiConnectorOptional.get();

        if (!Objects.equals(apiConnector.getId(), id)) {
            throw new ConfigurationException(
                "An API connector named '%s' already exists".formatted(componentName),
                ApiConnectorErrorType.API_CONNECTOR_NAME_ALREADY_EXISTS);
        }
    }

    private static void validateVersion(ApiConnector apiConnector, @Nullable Integer version) {
        if (version != null && apiConnector.getVersion() != version) {
            throw createVersionConflictException();
        }
    }

    private ApiConnectorDTO toApiConnectorDTO(ApiConnector apiConnector) {
        String specification = apiConnectorFileStorage.readApiConnectorSpecification(apiConnector.getSpecification());

        OpenAPI openAPI = parseOpenAPIContent(specification);

        List<ApiConnectorEndpoint> endpoints = openAPI.getPaths()
            .entrySet()
            .stream()
            .flatMap(entry -> {
                List<ApiConnectorEndpoint> curEndpoints = new ArrayList<>();

                String path = entry.getKey();
                PathItem pathItem = entry.getValue();

                if (pathItem.getDelete() != null) {
                    Operation operation = pathItem.getDelete();

                    ApiConnectorEndpoint endpoint = new ApiConnectorEndpoint(
                        path, operation.getOperationId(), operation.getDescription(), HttpMethod.DELETE);

                    endpoint.setId(generateEndpointId(path, HttpMethod.DELETE));

                    curEndpoints.add(endpoint);
                }

                if (pathItem.getGet() != null) {
                    Operation operation = pathItem.getGet();

                    ApiConnectorEndpoint endpoint = new ApiConnectorEndpoint(
                        path, operation.getOperationId(), operation.getDescription(), HttpMethod.GET);

                    endpoint.setId(generateEndpointId(path, HttpMethod.GET));

                    curEndpoints.add(endpoint);
                }

                if (pathItem.getPatch() != null) {
                    Operation operation = pathItem.getPatch();

                    ApiConnectorEndpoint endpoint = new ApiConnectorEndpoint(
                        path, operation.getOperationId(), operation.getDescription(), HttpMethod.PATCH);

                    endpoint.setId(generateEndpointId(path, HttpMethod.PATCH));

                    curEndpoints.add(endpoint);
                }

                if (pathItem.getPost() != null) {
                    Operation operation = pathItem.getPost();

                    ApiConnectorEndpoint endpoint = new ApiConnectorEndpoint(
                        path, operation.getOperationId(), operation.getDescription(), HttpMethod.POST);

                    endpoint.setId(generateEndpointId(path, HttpMethod.POST));

                    curEndpoints.add(endpoint);
                }

                if (pathItem.getPut() != null) {
                    Operation operation = pathItem.getPut();

                    ApiConnectorEndpoint endpoint = new ApiConnectorEndpoint(
                        path, operation.getOperationId(), operation.getDescription(), HttpMethod.PUT);

                    endpoint.setId(generateEndpointId(path, HttpMethod.PUT));

                    curEndpoints.add(endpoint);
                }

                return CollectionUtils.stream(curEndpoints);
            })
            .toList();

        return new ApiConnectorDTO(
            apiConnector, apiConnectorFileStorage.readApiConnectorDefinition(apiConnector.getDefinition()),
            specification, endpoints);
    }

    private static long generateEndpointId(String path, HttpMethod httpMethod) {
        String combined = path + ":" + httpMethod.name();

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(combined.getBytes(StandardCharsets.UTF_8));

            // Use first 8 bytes of SHA-256 hash for a long value with very low collision probability
            long result = 0;

            for (int i = 0; i < 8; i++) {
                result = (result << 8) | (hashBytes[i] & 0xFF);
            }

            return Math.abs(result);
        } catch (NoSuchAlgorithmException exception) {
            throw new RuntimeException("SHA-256 algorithm not available", exception);
        }
    }

    private static String convertComponentName(String componentName) {
        componentName = StringUtils.trim(componentName);

        componentName = componentName.toLowerCase();

        componentName = StringUtils.replaceChars(componentName, "-_", "..");

        componentName = StringUtils.replaceChars(componentName, " ", "");

        validateComponentName(componentName);

        return componentName;
    }

    private String getDescription(Info info) {
        return info.getDescription();
    }

    private String getTitle(String componentName, Info info) {
        String title = info.getTitle();

        if (StringUtils.isEmpty(title)) {
            String[] items = componentName.split("\\.");

            title = Arrays.stream(items)
                .map(StringUtils::capitalize)
                .collect(Collectors.joining(""));
        }

        return title;
    }

    private OpenAPI parseOpenAPIFile(String openApiPath) {
        SwaggerParseResult result = new OpenAPIParser().readLocation(openApiPath, null, null);

        OpenAPI openAPI = result.getOpenAPI();

        List<String> messages = result.getMessages();

        if (messages != null && !messages.isEmpty()) {
            throw new ConfigurationException(
                String.join("\n", messages), ApiConnectorErrorType.INVALID_API_CONNECTOR_DEFINITION);
        }

        return openAPI;
    }

    private OpenAPI parseOpenAPIContent(String specification) {
        SwaggerParseResult result = new OpenAPIParser().readContents(specification, null, null);

        OpenAPI openAPI = result.getOpenAPI();

        List<String> messages = result.getMessages();

        if (messages != null && !messages.isEmpty()) {
            throw new IllegalArgumentException(String.join("\n", messages));
        }

        return openAPI;
    }

    private record FileCleanupSynchronization(Runnable commitCleanup, Runnable rollbackCleanup)
        implements TransactionSynchronization {

        @Override
        public void afterCompletion(int status) {
            if (status == STATUS_COMMITTED) {
                commitCleanup.run();
            } else if (status == STATUS_ROLLED_BACK) {
                rollbackCleanup.run();
            }
        }
    }
}
