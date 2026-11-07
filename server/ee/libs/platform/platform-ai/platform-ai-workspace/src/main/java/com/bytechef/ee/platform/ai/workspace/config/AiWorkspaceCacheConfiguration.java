/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspace.config;

import com.bytechef.cache.LocalCaches;
import com.bytechef.ee.platform.ai.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.time.Duration;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
class AiWorkspaceCacheConfiguration {

    @Bean
    LocalCaches aiWorkspaceLocalCaches() {
        return new LocalCaches(Map.of(JobPrincipalWorkspaceResolver.CACHE_NAME, Duration.ofMinutes(5)));
    }
}
