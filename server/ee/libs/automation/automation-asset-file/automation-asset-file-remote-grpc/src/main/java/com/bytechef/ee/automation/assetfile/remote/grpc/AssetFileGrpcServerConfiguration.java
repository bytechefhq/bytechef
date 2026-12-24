/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.remote.grpc;

import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileTagService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnClass(name = "com.bytechef.automation.assetfile.facade.AssetFileSystemFacadeImpl")
@ConditionalOnEEVersion
@ConditionalOnProperty(prefix = "bytechef.asset-file", name = "enabled", havingValue = "true")
public class AssetFileGrpcServerConfiguration {

    @Bean
    AssetFileRemoteServiceGrpcServer assetFileRemoteServiceGrpcServer(
        AssetFileSystemFacade assetFileSystemFacade, AssetFileTagService assetFileTagService) {

        return new AssetFileRemoteServiceGrpcServer(assetFileSystemFacade, assetFileTagService);
    }
}
