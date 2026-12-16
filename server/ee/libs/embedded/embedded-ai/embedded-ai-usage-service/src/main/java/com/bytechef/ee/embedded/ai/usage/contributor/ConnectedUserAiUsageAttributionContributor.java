/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.usage.contributor;

import com.bytechef.ee.embedded.ai.usage.domain.ConnectedUserAiUsage;
import com.bytechef.ee.embedded.ai.usage.repository.ConnectedUserAiUsageRepository;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.platform.ai.usage.contributor.AiUsageAttributionContributor;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ConnectedUserAiUsageAttributionContributor implements AiUsageAttributionContributor {

    private final ConnectedUserAiUsageRepository connectedUserAiUsageRepository;
    private final ConnectedUserProjectService connectedUserProjectService;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationInstanceService integrationInstanceService;

    @SuppressFBWarnings("EI")
    public ConnectedUserAiUsageAttributionContributor(
        ConnectedUserAiUsageRepository connectedUserAiUsageRepository,
        ConnectedUserProjectService connectedUserProjectService,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceService integrationInstanceService) {

        this.connectedUserAiUsageRepository = connectedUserAiUsageRepository;
        this.connectedUserProjectService = connectedUserProjectService;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationInstanceService = integrationInstanceService;
    }

    @Override
    public void attribute(long aiUsageId, AiUsageContext aiUsageContext) {
        ConnectedUserAiUsage connectedUserAiUsage = createConnectedUserAiUsage(aiUsageId, aiUsageContext);

        if (connectedUserAiUsage != null) {
            connectedUserAiUsageRepository.save(connectedUserAiUsage);
        }
    }

    private @Nullable ConnectedUserAiUsage createConnectedUserAiUsage(long aiUsageId, AiUsageContext aiUsageContext) {
        Long connectedUserId = aiUsageContext.connectedUserId();
        Long jobPrincipalId = aiUsageContext.jobPrincipalId();
        PlatformType platformType = aiUsageContext.platformType();

        if (platformType == PlatformType.AUTOMATION && jobPrincipalId != null) {
            Optional<Long> connectedUserIdOptional = connectedUserProjectService.fetchConnectedUserId(jobPrincipalId);

            return connectedUserIdOptional.map(id -> new ConnectedUserAiUsage(aiUsageId, id, null, null))
                .orElse(null);
        }

        if (platformType != PlatformType.EMBEDDED) {
            return null;
        }

        IntegrationInstance integrationInstance = fetchIntegrationInstance(jobPrincipalId);

        if (integrationInstance == null) {
            return connectedUserId == null
                ? null : new ConnectedUserAiUsage(aiUsageId, connectedUserId, null, jobPrincipalId);
        }

        IntegrationInstanceConfiguration integrationInstanceConfiguration =
            integrationInstanceConfigurationService.getIntegrationInstanceConfiguration(
                integrationInstance.getIntegrationInstanceConfigurationId());

        return new ConnectedUserAiUsage(
            aiUsageId, integrationInstance.getConnectedUserId(), integrationInstanceConfiguration.getIntegrationId(),
            integrationInstance.getId());
    }

    private @Nullable IntegrationInstance fetchIntegrationInstance(@Nullable Long integrationInstanceId) {
        if (integrationInstanceId == null) {
            return null;
        }

        return integrationInstanceService.fetchIntegrationInstance(integrationInstanceId)
            .orElse(null);
    }
}
