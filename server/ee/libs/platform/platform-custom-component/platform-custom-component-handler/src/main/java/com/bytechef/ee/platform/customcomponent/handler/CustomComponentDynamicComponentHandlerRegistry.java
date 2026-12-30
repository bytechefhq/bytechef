/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.handler;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.service.CustomComponentService;
import com.bytechef.ee.platform.customcomponent.file.storage.CustomComponentFileStorage;
import com.bytechef.ee.platform.customcomponent.loader.ComponentHandlerLoader;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.definition.ComponentDefinitionWrapper;
import com.bytechef.platform.component.definition.ComponentHandlerWrapper;
import com.bytechef.platform.component.handler.DynamicComponentHandlerRegistry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class CustomComponentDynamicComponentHandlerRegistry implements DynamicComponentHandlerRegistry {

    private static final Logger log = LoggerFactory.getLogger(CustomComponentDynamicComponentHandlerRegistry.class);

    private final CacheManager cacheManager;
    private final CustomComponentFileStorage customComponentFileStorage;
    private final CustomComponentService customComponentService;
    private final boolean javaEnabled;

    @SuppressFBWarnings("EI")
    public CustomComponentDynamicComponentHandlerRegistry(
        ApplicationProperties applicationProperties, CacheManager cacheManager,
        CustomComponentFileStorage customComponentFileStorage, CustomComponentService customComponentService) {

        this.cacheManager = cacheManager;
        this.customComponentFileStorage = customComponentFileStorage;
        this.customComponentService = customComponentService;

        ApplicationProperties.Component component = applicationProperties.getComponent();

        ApplicationProperties.Component.CustomComponent customComponent = component.getCustomComponent();

        ApplicationProperties.Component.CustomComponent.Java java = customComponent.getJava();

        this.javaEnabled = java.isEnabled();
    }

    @Override
    public List<? extends ComponentHandler> getComponentHandlers() {
        return getComponentHandlers(CustomComponent::isEnabled);
    }

    @Override
    public List<? extends ComponentHandler> getComponentHandlers(String name) {
        return getComponentHandlers(customComponent -> Objects.equals(customComponent.getName(), name));
    }

    private List<? extends ComponentHandler> getComponentHandlers(Predicate<CustomComponent> predicate) {
        List<ComponentHandler> componentHandlers = new ArrayList<>();

        for (CustomComponent customComponent : customComponentService.getCustomComponents()) {
            if (customComponent.getStatus() != CustomComponent.Status.PUBLISHED || !predicate.test(customComponent)) {
                continue;
            }

            if (isJavaDisabled(customComponent)) {
                log.debug(
                    "Skipping Java custom component {} (version {}): Java custom components are disabled",
                    customComponent.getName(), customComponent.getComponentVersion());

                continue;
            }

            try {
                componentHandlers.add(
                    loadComponentHandler(customComponent, customComponent.getComponentVersion()));
            } catch (RuntimeException exception) {
                log.warn(
                    "Skipping custom component {} (version {}) — could not load it", customComponent.getName(),
                    customComponent.getComponentVersion(), exception);
            }
        }

        return componentHandlers;
    }

    @Override
    public Optional<ComponentHandler> fetchComponentHandler(String name, int componentVersion) {
        return customComponentService.fetchCustomComponent(name, componentVersion)
            .filter(customComponent -> customComponent.getStatus() == CustomComponent.Status.PUBLISHED)
            .filter(customComponent -> {
                if (isJavaDisabled(customComponent)) {
                    log.warn(
                        "Java custom component {} (version {}) is not loaded: Java custom components are disabled; " +
                            "set bytechef.component.custom-component.java.enabled=true to load them",
                        name, componentVersion);

                    return false;
                }

                return true;
            })
            .map(customComponent -> loadComponentHandler(customComponent, componentVersion));
    }

    private boolean isJavaDisabled(CustomComponent customComponent) {
        return !javaEnabled && customComponent.getLanguage() == CustomComponent.Language.JAVA;
    }

    private ComponentHandler loadComponentHandler(CustomComponent customComponent, int componentVersion) {
        URL url = customComponentFileStorage.getCustomComponentFileURL(customComponent.getComponent());

        ComponentHandler componentHandler = ComponentHandlerLoader.loadComponentHandler(
            url, customComponent.getLanguage(),
            EncodingUtils.base64EncodeToString(customComponent.toString()), cacheManager);

        ComponentDefinition componentDefinition = componentHandler.getDefinition();

        return new ComponentHandlerWrapper(
            new ComponentDefinitionWrapper(
                componentDefinition,
                componentDefinition.getActions()
                    .stream()
                    .map(actionDefinition -> (ActionDefinition) actionDefinition)
                    .toList()) {

                @Override
                public int getVersion() {
                    return componentVersion;
                }
            });
    }
}
