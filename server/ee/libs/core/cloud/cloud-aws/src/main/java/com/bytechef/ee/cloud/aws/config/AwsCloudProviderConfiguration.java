/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.cloud.aws.config;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.cloud.aws.auth.credentials.CustomAWSCredentialsProvider;
import com.bytechef.ee.cloud.aws.regions.providers.CustomAwsRegionProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.regions.providers.AwsRegionProvider;

/**
 * @version ee
 */
@Configuration
@ConditionalOnProperty(prefix = "bytechef", name = "cloud.provider", havingValue = "aws")
public class AwsCloudProviderConfiguration {

    private final ApplicationProperties.Cloud.Aws aws;

    public AwsCloudProviderConfiguration(ApplicationProperties applicationProperties) {
        this.aws = applicationProperties.getCloud()
            .getAws();
    }

    @Bean
    AwsCredentialsProvider customAwsCredentialsProvider() {
        return new CustomAWSCredentialsProvider(aws);
    }

    @Bean
    AwsRegionProvider customRegionProvider() {
        return new CustomAwsRegionProvider(aws);
    }
}
