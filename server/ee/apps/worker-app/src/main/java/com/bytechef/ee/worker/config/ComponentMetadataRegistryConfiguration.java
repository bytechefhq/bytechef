/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.worker.config;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.ee.discovery.metadata.ServiceMetadataRegistry;
import com.bytechef.ee.discovery.util.WorkerDiscoveryUtils;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.handler.DynamicComponentHandlerRegistry;
import java.util.List;
import java.util.Map;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@DependsOn("taskWorkerConfiguration")
public class ComponentMetadataRegistryConfiguration {

    private final ComponentDefinitionRegistry componentDefinitionRegistry;
    private final List<DynamicComponentHandlerRegistry> dynamicComponentHandlerRegistries;
    private final ServiceMetadataRegistry serviceMetadataRegistry;

    public ComponentMetadataRegistryConfiguration(
        ComponentDefinitionRegistry componentDefinitionRegistry,
        List<DynamicComponentHandlerRegistry> dynamicComponentHandlerRegistries,
        ServiceMetadataRegistry serviceMetadataRegistry) {

        this.componentDefinitionRegistry = componentDefinitionRegistry;
        this.dynamicComponentHandlerRegistries = List.copyOf(dynamicComponentHandlerRegistries);
        this.serviceMetadataRegistry = serviceMetadataRegistry;
    }

    @Bean
    ApplicationRunner componentMetadataRegistryApplicationRunner() {
        return args -> {
            List<ComponentDefinition> componentDefinitions =
                componentDefinitionRegistry.getStaticComponentDefinitions();

            serviceMetadataRegistry.registerMetadata(
                Map.of(
                    "components",
                    JsonUtils.write(
                        componentDefinitions.stream()
                            .map(ComponentDefinition::getName)
                            .distinct()
                            .map(name -> Map.of("name", name))
                            .toList()),
                    WorkerDiscoveryUtils.DYNAMIC_COMPONENTS_METADATA_KEY,
                    String.valueOf(!dynamicComponentHandlerRegistries.isEmpty())));
        };
    }
}
