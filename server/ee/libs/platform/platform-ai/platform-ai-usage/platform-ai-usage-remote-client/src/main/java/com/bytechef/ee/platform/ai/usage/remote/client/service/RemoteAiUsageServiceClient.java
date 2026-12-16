/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.remote.client.service;

import com.bytechef.ee.platform.ai.usage.service.AiUsageService;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteAiUsageServiceClient implements AiUsageService {

    private static final String AI_USAGE_SERVICE = "/remote/ai-usage-service";
    private static final String CONFIGURATION_APP = "configuration-app";

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteAiUsageServiceClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public void save(AiUsageEvent aiUsageEvent) {
        loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(CONFIGURATION_APP)
                .path(AI_USAGE_SERVICE + "/save")
                .build(),
            aiUsageEvent);
    }
}
