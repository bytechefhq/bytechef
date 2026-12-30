/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.codeworkflow.loader.IntegrationHandlerLoader;
import com.bytechef.ee.embedded.configuration.audit.IntegrationAuditEvents;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationCodeWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.exception.CodeWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.service.IntegrationCodeWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.facade.CodeWorkflowContainerFacade;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.embedded.integration.IntegrationHandler;
import com.bytechef.embedded.integration.definition.IntegrationDefinition;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.category.domain.Category;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.workflow.definition.WorkflowDefinition;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.CacheManager;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class IntegrationCodeWorkflowFacadeImpl implements IntegrationCodeWorkflowFacade {

    private final CacheManager cacheManager;
    private final CodeWorkflowContainerFacade codeWorkflowContainerFacade;
    private final IntegrationCodeWorkflowService integrationCodeWorkflowService;
    private final IntegrationFacade integrationFacade;
    private final IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;
    private final IntegrationService integrationService;
    private final IntegrationWorkflowService integrationWorkflowService;
    private final CodeWorkflowContainerService codeWorkflowContainerService;
    private final CodeWorkflowFileStorage codeWorkflowFileStorage;
    private final TagService tagService;
    private final List<WorkflowPreDeleteListener> workflowPreDeleteListeners;
    private final WorkflowService workflowService;
    private final boolean javaEnabled;

    @SuppressFBWarnings("EI")
    public IntegrationCodeWorkflowFacadeImpl(
        ApplicationProperties applicationProperties, CacheManager cacheManager,
        CodeWorkflowContainerFacade codeWorkflowContainerFacade,
        IntegrationCodeWorkflowService integrationCodeWorkflowService,
        IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade,
        IntegrationFacade integrationFacade, IntegrationService integrationService,
        IntegrationWorkflowService integrationWorkflowService,
        CodeWorkflowContainerService codeWorkflowContainerService,
        CodeWorkflowFileStorage codeWorkflowFileStorage, TagService tagService, WorkflowService workflowService,
        List<WorkflowPreDeleteListener> workflowPreDeleteListeners) {

        this.cacheManager = cacheManager;
        this.codeWorkflowContainerFacade = codeWorkflowContainerFacade;
        this.integrationCodeWorkflowService = integrationCodeWorkflowService;
        this.integrationFacade = integrationFacade;
        this.integrationInstanceConfigurationFacade = integrationInstanceConfigurationFacade;
        this.integrationService = integrationService;
        this.integrationWorkflowService = integrationWorkflowService;
        this.codeWorkflowContainerService = codeWorkflowContainerService;
        this.codeWorkflowFileStorage = codeWorkflowFileStorage;
        this.tagService = tagService;
        this.workflowService = workflowService;
        this.workflowPreDeleteListeners = workflowPreDeleteListeners;
        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();

        ApplicationProperties.Workflow.CodeWorkflow codeWorkflow = workflow.getCodeWorkflow();

        ApplicationProperties.Workflow.CodeWorkflow.Java java = codeWorkflow.getJava();

        this.javaEnabled = java.isEnabled();
    }

    @Override
    @Audited(event = IntegrationAuditEvents.INTEGRATION_CREATED, data = {
        @AuditData(key = "integrationId", value = "#result.id"),
        @AuditData(key = "name", value = "#result.name"),
        @AuditData(key = "componentName", value = "#componentName")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Integration createEmptyCodeWorkflow(String componentName, Language language) {
        return createEmptyCodeWorkflow(componentName, language, null, null, null, null, null);
    }

    @Override
    @Audited(event = IntegrationAuditEvents.INTEGRATION_CREATED, data = {
        @AuditData(key = "integrationId", value = "#result.id"),
        @AuditData(key = "name", value = "#result.name"),
        @AuditData(key = "componentName", value = "#componentName")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Integration createEmptyCodeWorkflow(
        String componentName, Language language, @Nullable String name, @Nullable String description,
        @Nullable Long categoryId, @Nullable List<String> tags, @Nullable String permissionExpression) {
        if (componentName == null || componentName.isBlank() || componentName.indexOf('"') >= 0
            || componentName.indexOf('\\') >= 0 || componentName.indexOf('\n') >= 0
            || componentName.indexOf('\r') >= 0) {

            throw new ConfigurationException(
                "Invalid code workflow name: must not be blank or contain quotes, backslashes, or newlines",
                CodeWorkflowErrorType.INVALID_CODE_WORKFLOW_NAME);
        }

        if (language != Language.JAVASCRIPT && language != Language.PYTHON) {
            throw new ConfigurationException(
                "Create-empty supports JavaScript and Python only",
                CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        String displayName = name == null || name.isBlank() ? componentName : name;

        validateName(displayName);

        String template = readTemplate(language);

        template = template.replace("__NAME__", componentName);
        template = template.replace("__DISPLAY_NAME__", displayName);

        byte[] bytes = template.getBytes(StandardCharsets.UTF_8);

        IntegrationDefinition integrationDefinition;

        try {
            integrationDefinition = loadIntegrationDefinition(language, bytes);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        Integration integration = createIntegration(
            integrationDefinition, name, description, categoryId, tags, permissionExpression);

        List<WorkflowDefinition> workflowDefinitions = integrationDefinition.getWorkflows()
            .orElseGet(List::of);

        saveDraft(integration, integrationDefinition, workflowDefinitions, bytes, language);

        return integration;
    }

    @Transactional(readOnly = true)
    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public List<Integration> getCodeWorkflowIntegrations() {
        List<Long> integrationIds = integrationCodeWorkflowService.getCodeWorkflowIntegrationIds();

        if (integrationIds.isEmpty()) {
            return List.of();
        }

        return integrationService.getIntegrations(integrationIds);
    }

    @Transactional(readOnly = true)
    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Optional<String> getCodeWorkflowLanguage(long integrationId) {
        return integrationCodeWorkflowService.fetchIntegrationCodeWorkflow(integrationId)
            .flatMap(this::fetchCodeWorkflowContainer)
            .map(codeWorkflowContainer -> codeWorkflowContainer.getLanguage()
                .name());
    }

    @Transactional(readOnly = true)
    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public String getCodeWorkflowSource(long integrationId) {
        CodeWorkflowContainer codeWorkflowContainer = getCodeWorkflowContainer(integrationId);

        if (codeWorkflowContainer.getLanguage() == Language.JAVA) {
            throw new ConfigurationException(
                "Java code workflows have no editable source", CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        return codeWorkflowFileStorage.readCodeWorkflowFileContent(codeWorkflowContainer.getWorkflows());
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void save(byte[] bytes, Language language) {
        publish(bytes, language);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void save(byte[] bytes, Language language, Environment environment, boolean enable) {
        PublishedIntegration publishedIntegration = publish(bytes, language);

        if (enable) {
            integrationInstanceConfigurationFacade.enableIntegrationVersion(
                publishedIntegration.integrationId(), publishedIntegration.integrationVersion(), environment);
        }
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void updateCodeWorkflowSource(long integrationId, String content) {
        CodeWorkflowContainer codeWorkflowContainer = getCodeWorkflowContainer(integrationId);

        Language language = codeWorkflowContainer.getLanguage();

        if (language == Language.JAVA) {
            throw new ConfigurationException(
                "Java code workflows have no editable source", CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        Integration integration = integrationService.getIntegration(integrationId);

        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        IntegrationDefinition integrationDefinition;

        try {
            integrationDefinition = loadIntegrationDefinition(language, bytes);
        } catch (Exception e) {
            throw new ConfigurationException(
                "Failed to load code workflow source: " + e.getMessage(), CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }

        if (!Objects.equals(integrationDefinition.getComponentName(), integration.getComponentName())) {
            throw new ConfigurationException(
                "Renaming a code workflow by editing its source is not supported (expected component name '"
                    + integration.getComponentName() + "')",
                CodeWorkflowErrorType.CODE_WORKFLOW_NAME_MISMATCH);
        }

        Optional<String> declaredName = integrationDefinition.getName();

        if (declaredName.isPresent() && !Objects.equals(declaredName.get(), integration.getName())) {
            integration = renameIntegration(integration, declaredName.get());
        }

        List<WorkflowDefinition> workflowDefinitions = integrationDefinition.getWorkflows()
            .orElseGet(List::of);

        saveDraft(integration, integrationDefinition, workflowDefinitions, bytes, language);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void renameCodeWorkflowSource(long integrationId) {
        Integration integration = integrationService.getIntegration(integrationId);

        CodeWorkflowContainer codeWorkflowContainer = getCodeWorkflowContainer(integrationId);

        Language language = codeWorkflowContainer.getLanguage();

        if (language == Language.JAVA) {
            return;
        }

        String content = codeWorkflowFileStorage.readCodeWorkflowFileContent(codeWorkflowContainer.getWorkflows());

        NamedSource namedSource = renameToIntegrationName(integration, language, content);

        if (!namedSource.renamed()) {
            return;
        }

        saveDraft(integration, namedSource.integrationDefinition(), language, namedSource.bytes());
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void restoreCodeWorkflowSource(long integrationId, int integrationVersion) {
        Integration integration = integrationService.getIntegration(integrationId);

        Optional<IntegrationCodeWorkflow> publishedIntegrationCodeWorkflowOptional =
            integrationCodeWorkflowService.fetchPublishedIntegrationCodeWorkflow(integrationId, integrationVersion);

        if (publishedIntegrationCodeWorkflowOptional.isEmpty()) {
            throw new ConfigurationException(
                "Integration version " + integrationVersion + " has no code workflow source to restore",
                CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }

        IntegrationCodeWorkflow publishedIntegrationCodeWorkflow = publishedIntegrationCodeWorkflowOptional.get();

        CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
            publishedIntegrationCodeWorkflow.getCodeWorkflowContainerId());

        Language language = codeWorkflowContainer.getLanguage();

        if (language == Language.JAVA) {
            if (!javaEnabled) {
                throw new ConfigurationException(
                    "Java code workflows are disabled", CodeWorkflowErrorType.JAVA_CODE_WORKFLOW_DISABLED);
            }

            byte[] bytes = codeWorkflowFileStorage.readCodeWorkflowFileBytes(codeWorkflowContainer.getWorkflows());

            saveDraft(integration, readIntegrationDefinition(language, bytes), language, bytes);

            return;
        }

        String content = codeWorkflowFileStorage.readCodeWorkflowFileContent(codeWorkflowContainer.getWorkflows());

        NamedSource namedSource = renameToIntegrationName(integration, language, content);

        saveDraft(integration, namedSource.integrationDefinition(), language, namedSource.bytes());
    }

    private NamedSource renameToIntegrationName(Integration integration, Language language, String content) {
        String integrationName = integration.getName();

        validateName(integrationName);

        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        IntegrationDefinition integrationDefinition = readIntegrationDefinition(language, bytes);

        Optional<String> declaredName = integrationDefinition.getName();

        if (declaredName.isEmpty() || Objects.equals(declaredName.get(), integrationName)) {
            return new NamedSource(bytes, integrationDefinition, false);
        }

        String renamedContent = rewriteDeclaredName(content, declaredName.get(), integrationName);

        bytes = renamedContent.getBytes(StandardCharsets.UTF_8);

        integrationDefinition = readIntegrationDefinition(language, bytes);

        Optional<String> renamedName = integrationDefinition.getName();

        if (!Objects.equals(renamedName.orElse(null), integrationName)) {
            throw new ConfigurationException(
                "Could not rename the code workflow to '" + integrationName +
                    "'; declare the integration name as a plain string literal",
                CodeWorkflowErrorType.CODE_WORKFLOW_NAME_MISMATCH);
        }

        return new NamedSource(bytes, integrationDefinition, true);
    }

    private void saveDraft(
        Integration integration, IntegrationDefinition integrationDefinition, Language language, byte[] bytes) {

        List<WorkflowDefinition> workflowDefinitions = integrationDefinition.getWorkflows()
            .orElseGet(List::of);

        saveDraft(integration, integrationDefinition, workflowDefinitions, bytes, language);
    }

    private Integration renameIntegration(Integration integration, String name) {
        validateName(name);

        integration.setName(name);

        return integrationService.update(integration);
    }

    private IntegrationDefinition readIntegrationDefinition(Language language, byte[] bytes) {
        try {
            return loadIntegrationDefinition(language, bytes);
        } catch (Exception e) {
            throw new ConfigurationException(
                "Failed to load code workflow source: " + e.getMessage(), CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }
    }

    private static String rewriteDeclaredName(String content, String declaredName, String newName) {
        Pattern pattern = Pattern.compile(
            "(?<!\\w)([\"']?name[\"']?\\s*[:=]\\s*)([\"'])" + Pattern.quote(declaredName) + "\\2");

        Matcher matcher = pattern.matcher(content);

        if (!matcher.find()) {
            return content;
        }

        return content.substring(0, matcher.start()) + matcher.group(1) + matcher.group(2) + newName +
            matcher.group(2) + content.substring(matcher.end());
    }

    private static void validateName(String name) {
        if (name == null || name.isBlank() || name.indexOf('"') >= 0 || name.indexOf('\\') >= 0
            || name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {

            throw new ConfigurationException(
                "Invalid code workflow name: must not be blank or contain quotes, backslashes, or newlines",
                CodeWorkflowErrorType.INVALID_CODE_WORKFLOW_NAME);
        }
    }

    private void saveDraft(
        Integration integration, IntegrationDefinition integrationDefinition,
        List<WorkflowDefinition> workflowDefinitions, byte[] bytes, Language language) {

        List<WorkflowDefinition> integrationWorkflowDefinitions = IntegrationImplicitConnections.addTo(
            workflowDefinitions, integration.getComponentName(), integration.getComponentVersion());

        long integrationId = Objects.requireNonNull(integration.getId());
        int draftIntegrationVersion = integration.getLastIntegrationVersion();

        IntegrationCodeWorkflow latestIntegrationCodeWorkflow = integrationCodeWorkflowService
            .fetchIntegrationCodeWorkflow(integrationId)
            .orElse(null);

        CodeWorkflowContainerFacade.CodeWorkflowReconciliation reconciliation;

        if (latestIntegrationCodeWorkflow != null
            && latestIntegrationCodeWorkflow.getIntegrationVersion() == draftIntegrationVersion) {

            CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
                latestIntegrationCodeWorkflow.getCodeWorkflowContainerId());

            if (codeWorkflowContainer.getLanguage() != language) {
                codeWorkflowContainer.setLanguage(language);
            }

            reconciliation = codeWorkflowContainerFacade.update(
                codeWorkflowContainer, integrationDefinition.getVersion(), integrationWorkflowDefinitions, bytes,
                PlatformType.EMBEDDED);
        } else {
            Map<String, String> reusableWorkflowNameIds = latestIntegrationCodeWorkflow == null
                ? Map.of()
                : resolveDraftWorkflowNameIds(latestIntegrationCodeWorkflow, integrationId, draftIntegrationVersion);

            reconciliation = codeWorkflowContainerFacade.create(
                integrationDefinition.getComponentName(), integrationDefinition.getVersion(),
                integrationWorkflowDefinitions, language, bytes, PlatformType.EMBEDDED, reusableWorkflowNameIds);

            integrationCodeWorkflowService.create(reconciliation.codeWorkflowContainer(), integration);
        }

        for (String workflowId : reconciliation.addedWorkflowNameIds()
            .values()) {

            integrationWorkflowService.addWorkflow(integrationId, draftIntegrationVersion, workflowId);
        }

        for (String workflowId : reconciliation.removedWorkflowNameIds()
            .values()) {

            integrationWorkflowService.delete(integrationId, draftIntegrationVersion, workflowId);

            for (WorkflowPreDeleteListener workflowPreDeleteListener : workflowPreDeleteListeners) {
                workflowPreDeleteListener.onWorkflowPreDelete(workflowId);
            }

            workflowService.delete(workflowId);
        }
    }

    private PublishedIntegration publish(byte[] bytes, Language language) {
        if (language == Language.RUBY) {
            throw new ConfigurationException(
                "Uploading of Ruby code workflows is temporarily disabled",
                CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        if (!javaEnabled && language == Language.JAVA) {
            throw new ConfigurationException(
                "Uploading of Java code workflows is disabled",
                CodeWorkflowErrorType.JAVA_CODE_WORKFLOW_UPLOAD_DISABLED);
        }

        IntegrationDefinition integrationDefinition;

        try {
            integrationDefinition = loadIntegrationDefinition(language, bytes);
        } catch (Exception e) {
            throw new ConfigurationException(
                "Failed to load code workflow source: " + e.getMessage(), CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }

        Integration integration = resolveUploadTarget(integrationDefinition);

        int integrationVersion = deployInto(integration, integrationDefinition, bytes, language);

        return new PublishedIntegration(Objects.requireNonNull(integration.getId()), integrationVersion);
    }

    private Map<String, String> resolveDraftWorkflowNameIds(
        IntegrationCodeWorkflow publishedIntegrationCodeWorkflow, long integrationId, int draftIntegrationVersion) {

        CodeWorkflowContainer publishedCodeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
            publishedIntegrationCodeWorkflow.getCodeWorkflowContainerId());

        Map<String, String> publishedWorkflowNameIds = publishedCodeWorkflowContainer.getWorkflowNameIds();

        Map<String, String> workflowIdUuids = integrationWorkflowService.getIntegrationWorkflows(
            integrationId, publishedIntegrationCodeWorkflow.getIntegrationVersion())
            .stream()
            .collect(Collectors.toMap(IntegrationWorkflow::getWorkflowId, IntegrationWorkflow::getUuidAsString));

        Map<String, String> uuidDraftWorkflowIds = integrationWorkflowService.getIntegrationWorkflows(
            integrationId, draftIntegrationVersion)
            .stream()
            .collect(Collectors.toMap(IntegrationWorkflow::getUuidAsString, IntegrationWorkflow::getWorkflowId));

        Map<String, String> draftWorkflowNameIds = new HashMap<>();

        for (Map.Entry<String, String> entry : publishedWorkflowNameIds.entrySet()) {
            String uuid = workflowIdUuids.get(entry.getValue());

            String draftWorkflowId = uuid == null ? null : uuidDraftWorkflowIds.get(uuid);

            if (draftWorkflowId != null) {
                draftWorkflowNameIds.put(entry.getKey(), draftWorkflowId);
            }
        }

        return draftWorkflowNameIds;
    }

    private CodeWorkflowContainer getCodeWorkflowContainer(long integrationId) {
        IntegrationCodeWorkflow integrationCodeWorkflow = integrationCodeWorkflowService
            .fetchIntegrationCodeWorkflow(integrationId)
            .orElseThrow(() -> new ConfigurationException(
                "No code workflow exists for integration " + integrationId,
                CodeWorkflowErrorType.SOURCE_LOAD_FAILED));

        return codeWorkflowContainerService.getCodeWorkflowContainer(
            integrationCodeWorkflow.getCodeWorkflowContainerId());
    }

    private Optional<CodeWorkflowContainer> fetchCodeWorkflowContainer(
        IntegrationCodeWorkflow integrationCodeWorkflow) {

        try {
            return Optional.of(
                codeWorkflowContainerService.getCodeWorkflowContainer(
                    integrationCodeWorkflow.getCodeWorkflowContainerId()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private int deployInto(
        Integration integration, IntegrationDefinition integrationDefinition, byte[] bytes, Language language) {

        int integrationVersion = integration.getLastIntegrationVersion();

        List<WorkflowDefinition> workflowDefinitions = integrationDefinition.getWorkflows()
            .orElseGet(List::of);

        saveDraft(integration, integrationDefinition, workflowDefinitions, bytes, language);

        integrationFacade.publishIntegration(Objects.requireNonNull(integration.getId()), null);

        return integrationVersion;
    }

    private Integration resolveUploadTarget(IntegrationDefinition integrationDefinition) {
        String componentName = integrationDefinition.getComponentName();

        List<Integration> integrations = integrationService.getIntegrations(componentName)
            .stream()
            .filter(integration -> integrationCodeWorkflowService.fetchIntegrationCodeWorkflow(integration.getId())
                .isPresent())
            .toList();

        if (integrations.size() > 1) {
            throw new ConfigurationException(
                "Component '" + componentName + "' backs more than one code integration, so an upload cannot tell "
                    + "which to redeploy; edit the one you mean in the source editor instead",
                CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS);
        }

        if (integrations.isEmpty()) {
            return createIntegration(integrationDefinition, null, null, null, null, null);
        }

        return updateIntegration(integrations.getFirst(), integrationDefinition);
    }

    private Integration createIntegration(
        IntegrationDefinition integrationDefinition, @Nullable String name, @Nullable String description,
        @Nullable Long categoryId, @Nullable List<String> tags, @Nullable String permissionExpression) {

        Integration integration = new Integration();

        integration.setComponentName(integrationDefinition.getComponentName());
        integration.setComponentVersion(integrationDefinition.getComponentVersion());
        integration.setDescription(
            description == null || description.isBlank()
                ? integrationDefinition.getDescription()
                    .orElse(null)
                : description);
        integration.setName(
            name == null || name.isBlank()
                ? integrationDefinition.getName()
                    .orElse(integrationDefinition.getComponentName())
                : name);
        integration.setPermissionExpression(permissionExpression);

        if (categoryId != null) {
            integration.setCategory(new Category(categoryId));
        }

        if (tags != null && !tags.isEmpty()) {
            integration.setTags(
                tagService.save(
                    tags.stream()
                        .map(Tag::new)
                        .toList()));
        }

        return integrationService.create(integration);
    }

    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private IntegrationDefinition loadIntegrationDefinition(Language language, byte[] bytes) throws IOException {
        Path path = Files.createTempFile("code_workflow_integration", language.getExtension());

        Files.write(path, bytes);

        URI uri = path.toUri();

        try {
            IntegrationHandler integrationHandler = IntegrationHandlerLoader.loadIntegrationHandler(
                uri.toURL(), language, uri + UUID.randomUUID()
                    .toString(),
                cacheManager);

            return integrationHandler.getDefinition();
        } finally {
            Files.delete(path);
        }
    }

    private Integration updateIntegration(Integration integration, IntegrationDefinition integrationDefinition) {
        integration.setComponentVersion(integrationDefinition.getComponentVersion());
        integration.setDescription(
            integrationDefinition.getDescription()
                .orElse(null));

        integrationDefinition.getName()
            .ifPresent(integration::setName);

        return integrationService.update(integration);
    }

    private static String readTemplate(Language language) {
        String resource = "integration-code-workflow-templates/starter." + language.getExtension();

        try (InputStream inputStream = IntegrationCodeWorkflowFacadeImpl.class.getClassLoader()
            .getResourceAsStream(resource)) {

            if (inputStream == null) {
                throw new IllegalStateException("Missing starter template: " + resource);
            }

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private record NamedSource(byte[] bytes, IntegrationDefinition integrationDefinition, boolean renamed) {
    }

    private record PublishedIntegration(long integrationId, int integrationVersion) {
    }
}
