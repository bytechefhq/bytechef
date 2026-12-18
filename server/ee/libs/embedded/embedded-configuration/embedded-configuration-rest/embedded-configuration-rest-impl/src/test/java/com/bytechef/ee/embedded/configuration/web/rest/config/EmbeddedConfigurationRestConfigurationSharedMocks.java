/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.web.rest.config;

import com.bytechef.ee.embedded.configuration.facade.AutomationProjectCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserConnectionFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationCategoryFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationTagFacade;
import com.bytechef.ee.embedded.configuration.facade.WebhookTriggerTestFacade;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@MockitoBean(types = {
    AutomationProjectCodeWorkflowFacade.class, ComponentDefinitionService.class,
    com.bytechef.ee.embedded.configuration.facade.ConnectionFacade.class, ConnectionFacade.class,
    ConnectedUserConnectionFacade.class, IntegrationCategoryFacade.class, IntegrationCodeWorkflowFacade.class,
    IntegrationTagFacade.class, WebhookTriggerTestFacade.class
})
public @interface EmbeddedConfigurationRestConfigurationSharedMocks {
}
