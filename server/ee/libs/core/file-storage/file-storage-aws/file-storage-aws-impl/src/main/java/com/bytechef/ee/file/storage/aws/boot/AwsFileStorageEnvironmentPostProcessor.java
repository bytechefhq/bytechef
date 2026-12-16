/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.file.storage.aws.boot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AwsFileStorageEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final List<String> S3_PROVIDER_PROPERTY_NAMES = List.of(
        "bytechef.ai.auto-memory.provider", "bytechef.data-storage.provider", "bytechef.file-storage.provider");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> source = new HashMap<>();

        for (String providerPropertyName : S3_PROVIDER_PROPERTY_NAMES) {
            if ("aws".equalsIgnoreCase(environment.getProperty(providerPropertyName, String.class))) {
                source.put("spring.cloud.aws.s3.enabled", true);
            }
        }

        MapPropertySource mapPropertySource = new MapPropertySource(
            "Custom Spring Cloud AWS S3 File Storage Config", source);

        MutablePropertySources mutablePropertySources = environment.getPropertySources();

        mutablePropertySources.addFirst(mapPropertySource);
    }
}
