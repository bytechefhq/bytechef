/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CreateApiCollectionToolCallbackTest {

    @Test
    void testRefusesAVersionThatLoosensTheApprovalsOfAnAgent() {
        ApiCollectionFacade apiCollectionFacade = mock(ApiCollectionFacade.class);
        ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);

        when(projectDeploymentFacade.fetchAgentApprovalLockReason(42L, Environment.PRODUCTION, 3))
            .thenReturn(Optional.of("Locked"));

        CreateApiCollectionToolCallback toolCallback = new CreateApiCollectionToolCallback(
            apiCollectionFacade, projectDeploymentFacade, mock(ProjectFacade.class));

        String result = toolCallback.call(
            "{\"projectId\":\"42\",\"projectVersion\":3,\"environment\":\"PRODUCTION\",\"name\":\"Billing\"," +
                "\"contextPath\":\"billing\"}");

        assertThat(result).isEqualTo("{\"error\":\"Locked\"}");

        verifyNoInteractions(apiCollectionFacade);
    }
}
