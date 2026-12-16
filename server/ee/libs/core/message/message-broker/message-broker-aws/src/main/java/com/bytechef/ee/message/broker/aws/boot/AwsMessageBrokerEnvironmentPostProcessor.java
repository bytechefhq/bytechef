/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.message.broker.aws.boot;

import com.bytechef.message.broker.redis.control.DataRedisAutoConfigurationEnabler;
import java.util.HashMap;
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
public class AwsMessageBrokerEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> source = new HashMap<>();

        if ("aws".equalsIgnoreCase(environment.getProperty("bytechef.message-broker.provider", String.class))) {
            source.put("spring.cloud.aws.sqs.enabled", true);

            String controlProvider = environment.getProperty("bytechef.message-broker.aws.control-provider");

            if ("redis".equalsIgnoreCase(controlProvider)) {
                source.putAll(DataRedisAutoConfigurationEnabler.getProperties(environment));
            }
        }

        MapPropertySource mapPropertySource = new MapPropertySource(
            "Custom Spring Cloud AWS SQS Message Broker Config", source);

        MutablePropertySources mutablePropertySources = environment.getPropertySources();

        mutablePropertySources.addFirst(mapPropertySource);
    }
}
