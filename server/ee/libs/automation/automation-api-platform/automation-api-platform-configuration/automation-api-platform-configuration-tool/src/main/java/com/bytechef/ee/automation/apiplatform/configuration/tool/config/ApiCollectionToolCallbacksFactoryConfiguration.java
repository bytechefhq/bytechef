/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool.config;

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.tool.ApiCollectionToolCallbacksFactory;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@AutoConfiguration
@ConditionalOnEEVersion
public class ApiCollectionToolCallbacksFactoryConfiguration {

    @Bean
    @ConditionalOnBean({
        ApiCollectionFacade.class, ProjectDeploymentFacade.class, ProjectFacade.class, ProjectWorkflowFacade.class
    })
    ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory(
        ApiCollectionFacade apiCollectionFacade, ProjectDeploymentFacade projectDeploymentFacade,
        ProjectFacade projectFacade, ProjectWorkflowFacade projectWorkflowFacade) {

        return new ApiCollectionToolCallbacksFactory(
            apiCollectionFacade, projectDeploymentFacade, projectFacade, projectWorkflowFacade);
    }
}
