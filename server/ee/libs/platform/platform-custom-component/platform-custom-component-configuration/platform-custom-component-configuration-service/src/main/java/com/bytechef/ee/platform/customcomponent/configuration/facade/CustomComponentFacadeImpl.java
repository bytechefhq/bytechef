/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.facade;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.TriggerDefinition;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.customcomponent.configuration.audit.CustomComponentAuditEvents;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent.Language;
import com.bytechef.ee.platform.customcomponent.configuration.exception.CustomComponentErrorType;
import com.bytechef.ee.platform.customcomponent.configuration.service.CustomComponentService;
import com.bytechef.ee.platform.customcomponent.file.storage.CustomComponentFileStorage;
import com.bytechef.ee.platform.customcomponent.loader.ComponentHandlerLoader;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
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
public class CustomComponentFacadeImpl implements CustomComponentFacade {

    private static final Pattern NAME_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9]{0,127}$");

    private final ObjectProvider<ComponentDefinitionService> componentDefinitionServiceProvider;
    private final CustomComponentService customComponentService;
    private final CustomComponentFileStorage customComponentFileStorage;
    private final boolean javaEnabled;

    @SuppressFBWarnings("EI")
    public CustomComponentFacadeImpl(
        ApplicationProperties applicationProperties, CustomComponentService customComponentService,
        CustomComponentFileStorage customComponentFileStorage,
        ObjectProvider<ComponentDefinitionService> componentDefinitionServiceProvider) {

        this.componentDefinitionServiceProvider = componentDefinitionServiceProvider;
        this.customComponentService = customComponentService;
        this.customComponentFileStorage = customComponentFileStorage;
        ApplicationProperties.Component component = applicationProperties.getComponent();

        ApplicationProperties.Component.CustomComponent customComponent = component.getCustomComponent();

        ApplicationProperties.Component.CustomComponent.Java java = customComponent.getJava();

        this.javaEnabled = java.isEnabled();
    }

    @Override
    @Audited(event = CustomComponentAuditEvents.CUSTOM_COMPONENT_CREATED, data = {
        @AuditData(key = "customComponentId", value = "#result?.id"),
        @AuditData(key = "name", value = "#result?.name"),
        @AuditData(key = "version", value = "#result?.componentVersion"),
        @AuditData(key = "language", value = "#language")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public CustomComponent createEmptyCustomComponent(String name, Language language) {
        validateComponentName(name);

        if (language != Language.JAVASCRIPT && language != Language.PYTHON) {
            throw new ConfigurationException(
                "Only JavaScript and Python custom components can be created empty",
                CustomComponentErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        if (customComponentService.fetchLatestCustomComponent(name)
            .isPresent()) {
            throw new ConfigurationException(
                "A custom component named '" + name + "' already exists",
                CustomComponentErrorType.COMPONENT_ALREADY_EXISTS);
        }

        validateNotBuiltInComponentName(name);

        String template = readTemplate(language).replace("__NAME__", name);

        byte[] bytes = template.getBytes(StandardCharsets.UTF_8);

        try {
            ComponentDefinition componentDefinition = loadComponentDefinition(language, bytes);

            FileEntry componentFileEntry = customComponentFileStorage.storeCustomComponentFile(
                componentDefinition.getName() + "_" + componentDefinition.getVersion() + "." + language.getExtension(),
                bytes);

            return create(
                language, componentDefinition, componentDefinition.getVersion(), componentFileEntry,
                CustomComponent.Status.DRAFT, null);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    @Audited(event = CustomComponentAuditEvents.CUSTOM_COMPONENT_DELETED, data = {
        @AuditData(key = "customComponentId", value = "#id")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void delete(Long id) {
        CustomComponent customComponent = customComponentService.getCustomComponent(id);

        customComponentService.delete(id);

        customComponentFileStorage.deleteCustomComponentFile(customComponent.getComponent());
    }

    @Override
    @Audited(event = CustomComponentAuditEvents.CUSTOM_COMPONENT_ENABLED_UPDATED, data = {
        @AuditData(key = "customComponentId", value = "#id"),
        @AuditData(key = "enabled", value = "#enable")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void enableCustomComponent(long id, boolean enable) {
        customComponentService.enableCustomComponent(id, enable);
    }

    @Transactional(readOnly = true)
    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public CustomComponent getCustomComponent(long id) {
        return customComponentService.getCustomComponent(id);
    }

    @Transactional(readOnly = true)
    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public CustomComponentDefinitionRecord getCustomComponentDefinition(Long id) {
        CustomComponent customComponent = customComponentService.getCustomComponent(id);

        if (!javaEnabled && customComponent.getLanguage() == Language.JAVA) {
            throw new ConfigurationException(
                "Java custom components are disabled", CustomComponentErrorType.JAVA_CUSTOM_COMPONENT_DISABLED);
        }

        URL componentUrl = customComponentFileStorage.getCustomComponentFileURL(customComponent.getComponent());

        ComponentDefinition componentDefinition = ComponentHandlerLoader.loadComponentDefinition(
            componentUrl, customComponent.getLanguage());

        List<ActionDefinitionRecord> actions = componentDefinition.getActions()
            .stream()
            .map(this::toActionDefinitionRecord)
            .toList();

        List<TriggerDefinitionRecord> triggers = componentDefinition.getTriggers()
            .stream()
            .map(this::toTriggerDefinitionRecord)
            .toList();

        return new CustomComponentDefinitionRecord(actions, triggers);
    }

    @Transactional(readOnly = true)
    @Override
    public List<CustomComponent> getCustomComponents() {
        return customComponentService.getCustomComponents();
    }

    @Transactional(readOnly = true)
    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public String getCustomComponentSource(long id) {
        CustomComponent customComponent = customComponentService.getCustomComponent(id);

        if (customComponent.getLanguage() == Language.JAVA) {
            throw new ConfigurationException(
                "Java custom components have no editable source", CustomComponentErrorType.JAVA_SOURCE_NOT_EDITABLE);
        }

        return customComponentFileStorage.readCustomComponentFileContent(customComponent.getComponent());
    }

    @Override
    @Audited(event = CustomComponentAuditEvents.CUSTOM_COMPONENT_SAVED, data = {
        @AuditData(key = "customComponentId", value = "#result?.id"),
        @AuditData(key = "name", value = "#result?.name"),
        @AuditData(key = "version", value = "#result?.componentVersion"),
        @AuditData(key = "language", value = "#language")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public CustomComponent save(byte[] bytes, Language language) {
        if (language == Language.RUBY) {
            throw new ConfigurationException(
                "Uploading of Ruby custom components is temporarily disabled",
                CustomComponentErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        if (!javaEnabled && language == Language.JAVA) {
            throw new ConfigurationException(
                "Uploading of Java custom components is disabled",
                CustomComponentErrorType.JAVA_CUSTOM_COMPONENT_UPLOAD_DISABLED);
        }

        try {
            ComponentDefinition componentDefinition = loadComponentDefinition(language, bytes);

            validateComponentDefinition(componentDefinition);

            int version = componentDefinition.getVersion();

            Optional<CustomComponent> existingCustomComponent = customComponentService.fetchCustomComponent(
                componentDefinition.getName(), version);

            existingCustomComponent
                .filter(customComponent -> customComponent.getStatus() == CustomComponent.Status.DRAFT)
                .ifPresent(customComponent -> {
                    throw new ConfigurationException(
                        "Version " + version + " of '" + componentDefinition.getName() +
                            "' is owned by a draft; publish or delete the draft first",
                        CustomComponentErrorType.VERSION_ALREADY_EXISTS);
                });

            existingCustomComponent
                .filter(customComponent -> customComponent.getLanguage() != language)
                .ifPresent(customComponent -> {
                    throw new ConfigurationException(
                        "Version " + version + " of '" + componentDefinition.getName() + "' is written in " +
                            customComponent.getLanguage() + "; a replacement upload must use the same language",
                        CustomComponentErrorType.LANGUAGE_MISMATCH);
                });

            FileEntry componentFileEntry = customComponentFileStorage.storeCustomComponentFile(
                componentDefinition.getName() + "_" + version + "." + language.getExtension(), bytes);

            return existingCustomComponent
                .map(customComponent -> updateUploaded(customComponent, componentDefinition, componentFileEntry))
                .orElseGet(() -> create(
                    language, componentDefinition, version, componentFileEntry, CustomComponent.Status.PUBLISHED,
                    Instant.now()));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    @Audited(event = CustomComponentAuditEvents.CUSTOM_COMPONENT_PUBLISHED, data = {
        @AuditData(key = "customComponentId", value = "#id"),
        @AuditData(key = "name", value = "#result?.name"),
        @AuditData(key = "version", value = "#result?.componentVersion")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public CustomComponent publishCustomComponent(long id) {
        return customComponentService.publishCustomComponent(id);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public CustomComponent updateCustomComponentSource(long id, String content) {
        CustomComponent customComponent = customComponentService.getCustomComponent(id);

        Language language = customComponent.getLanguage();

        if (language == Language.JAVA) {
            throw new ConfigurationException(
                "Java custom components have no editable source", CustomComponentErrorType.JAVA_SOURCE_NOT_EDITABLE);
        }

        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        try {
            ComponentDefinition componentDefinition = loadComponentDefinition(language, bytes);

            if (!Objects.equals(componentDefinition.getName(), customComponent.getName())) {
                throw new ConfigurationException(
                    "Renaming a component by editing its source is not supported (expected name '"
                        + customComponent.getName() + "')",
                    CustomComponentErrorType.SOURCE_RENAME_UNSUPPORTED);
            }

            validateComponentDefinition(componentDefinition);

            if (customComponent.getStatus() == CustomComponent.Status.DRAFT) {
                return updateDraft(customComponent, componentDefinition, language, bytes);
            }

            return createDraftFromPublished(customComponent, componentDefinition, language, bytes);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private CustomComponent updateDraft(
        CustomComponent customComponent, ComponentDefinition componentDefinition, Language language, byte[] bytes) {

        int newComponentVersion = componentDefinition.getVersion();

        if (newComponentVersion != customComponent.getComponentVersion()) {
            customComponentService.fetchCustomComponent(customComponent.getName(), newComponentVersion)
                .filter(existing -> !Objects.equals(existing.getId(), customComponent.getId()))
                .ifPresent(existing -> {
                    throw new ConfigurationException(
                        "Version " + newComponentVersion + " of component '" + customComponent.getName() +
                            "' already exists",
                        CustomComponentErrorType.VERSION_ALREADY_EXISTS);
                });
        }

        FileEntry oldComponentFileEntry = customComponent.getComponent();

        FileEntry componentFileEntry = customComponentFileStorage.storeCustomComponentFile(
            componentDefinition.getName() + "_" + newComponentVersion + "." + language.getExtension(), bytes);

        customComponent.setComponent(componentFileEntry);
        customComponent.setComponentVersion(newComponentVersion);
        customComponent.setDescription(OptionalUtils.orElse(componentDefinition.getDescription(), null));
        customComponent.setIcon(OptionalUtils.orElse(componentDefinition.getIcon(), null));
        customComponent.setTitle(OptionalUtils.orElse(componentDefinition.getTitle(), null));

        CustomComponent savedCustomComponent = customComponentService.update(customComponent);

        if (oldComponentFileEntry != null &&
            !Objects.equals(oldComponentFileEntry.getUrl(), componentFileEntry.getUrl())) {

            customComponentFileStorage.deleteCustomComponentFile(oldComponentFileEntry);
        }

        return savedCustomComponent;
    }

    private CustomComponent createDraftFromPublished(
        CustomComponent publishedCustomComponent, ComponentDefinition componentDefinition, Language language,
        byte[] bytes) {

        String name = publishedCustomComponent.getName();

        customComponentService.fetchDraftCustomComponent(name)
            .ifPresent(draft -> {
                throw new ConfigurationException(
                    "A draft (version " + draft.getComponentVersion() + ") of component '" + name +
                        "' already exists; edit that draft instead",
                    CustomComponentErrorType.DRAFT_ALREADY_EXISTS);
            });

        int latestComponentVersion = customComponentService.fetchLatestCustomComponent(name)
            .map(CustomComponent::getComponentVersion)
            .orElse(0);

        if (componentDefinition.getVersion() <= latestComponentVersion) {
            throw new ConfigurationException(
                "Editing published version " + publishedCustomComponent.getComponentVersion() +
                    " requires raising the version declared in the source above " + latestComponentVersion +
                    " to start a new draft",
                CustomComponentErrorType.VERSION_NOT_BUMPED);
        }

        FileEntry componentFileEntry = customComponentFileStorage.storeCustomComponentFile(
            componentDefinition.getName() + "_" + componentDefinition.getVersion() + "." + language.getExtension(),
            bytes);

        return create(language, componentDefinition, componentDefinition.getVersion(), componentFileEntry,
            CustomComponent.Status.DRAFT, null);
    }

    private CustomComponent create(
        Language language, ComponentDefinition componentDefinition, int componentVersion,
        FileEntry componentFileEntry, CustomComponent.Status status, Instant publishedDate) {

        CustomComponent customComponent = new CustomComponent();

        customComponent.setComponentVersion(componentVersion);
        customComponent.setComponent(componentFileEntry);
        customComponent.setDescription(OptionalUtils.orElse(componentDefinition.getDescription(), null));
        customComponent.setEnabled(true);
        customComponent.setIcon(OptionalUtils.orElse(componentDefinition.getIcon(), null));
        customComponent.setName(componentDefinition.getName());
        customComponent.setPublishedDate(publishedDate);
        customComponent.setStatus(status);
        customComponent.setTitle(OptionalUtils.orElse(componentDefinition.getTitle(), null));
        customComponent.setLanguage(language);

        return customComponentService.create(customComponent);
    }

    /**
     * Security Note: PATH_TRAVERSAL_IN - Temporary files are created with system-generated names in the temp directory,
     * not user-controlled paths. Access is restricted to administrators.
     */
    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private ComponentDefinition loadComponentDefinition(Language language, byte[] bytes) throws IOException {
        Path path = Files.createTempFile("custom_component", language.getExtension());

        Files.write(path, bytes);

        URI uri = path.toUri();

        try {
            return ComponentHandlerLoader.loadComponentDefinition(uri.toURL(), language);
        } finally {
            Files.delete(path);
        }
    }

    private static String readTemplate(Language language) {
        String resource = "custom-component-templates/starter." + language.getExtension();

        try (InputStream inputStream =
            CustomComponentFacadeImpl.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (inputStream == null) {
                throw new IllegalStateException("Missing starter template: " + resource);
            }

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private ActionDefinitionRecord toActionDefinitionRecord(ActionDefinition actionDefinition) {
        return new ActionDefinitionRecord(
            actionDefinition.getName(),
            OptionalUtils.orElse(actionDefinition.getTitle(), null),
            OptionalUtils.orElse(actionDefinition.getDescription(), null));
    }

    private TriggerDefinitionRecord toTriggerDefinitionRecord(TriggerDefinition triggerDefinition) {
        return new TriggerDefinitionRecord(
            triggerDefinition.getName(),
            OptionalUtils.orElse(triggerDefinition.getTitle(), null),
            OptionalUtils.orElse(triggerDefinition.getDescription(), null));
    }

    private void validateComponentDefinition(ComponentDefinition componentDefinition) {
        String name = componentDefinition.getName();

        validateComponentName(name);
        validateNotBuiltInComponentName(name);

        for (ActionDefinition actionDefinition : componentDefinition.getActions()) {
            validateOperationName("action", actionDefinition.getName());
        }

        for (TriggerDefinition triggerDefinition : componentDefinition.getTriggers()) {
            validateOperationName("trigger", triggerDefinition.getName());
        }
    }

    private static void validateComponentName(String name) {
        if (name == null || !NAME_PATTERN.matcher(name)
            .matches()) {

            throw new ConfigurationException(
                "Invalid component name '" + name + "': it must start with a letter and contain only letters and " +
                    "digits (at most 128 characters), for example 'acmeTasks'",
                CustomComponentErrorType.INVALID_COMPONENT_NAME);
        }
    }

    private void validateNotBuiltInComponentName(String name) {
        if (customComponentService.fetchLatestCustomComponent(name)
            .isPresent()) {

            return;
        }

        ComponentDefinitionService componentDefinitionService = componentDefinitionServiceProvider.getIfAvailable();

        if (componentDefinitionService != null && componentDefinitionService.hasComponentDefinition(name, null)) {
            throw new ConfigurationException(
                "Invalid component name '" + name + "': a built-in component already uses this name",
                CustomComponentErrorType.INVALID_COMPONENT_NAME);
        }
    }

    private static void validateOperationName(String operationType, String name) {
        if (name == null || !NAME_PATTERN.matcher(name)
            .matches()) {

            throw new ConfigurationException(
                "Invalid " + operationType + " name '" + name + "': it must start with a letter and contain only " +
                    "letters and digits (at most 128 characters)",
                CustomComponentErrorType.INVALID_COMPONENT_NAME);
        }
    }

    private CustomComponent update(CustomComponent customComponent, ComponentDefinition componentDefinition) {
        customComponent.setDescription(
            OptionalUtils.orElse(componentDefinition.getDescription(), null));
        customComponent.setIcon(OptionalUtils.orElse(componentDefinition.getIcon(), null));
        customComponent.setTitle(OptionalUtils.orElse(componentDefinition.getTitle(), null));

        return customComponentService.update(customComponent);
    }

    private CustomComponent updateUploaded(
        CustomComponent customComponent, ComponentDefinition componentDefinition, FileEntry componentFileEntry) {

        customComponent.setComponent(componentFileEntry);

        return update(customComponent, componentDefinition);
    }
}
