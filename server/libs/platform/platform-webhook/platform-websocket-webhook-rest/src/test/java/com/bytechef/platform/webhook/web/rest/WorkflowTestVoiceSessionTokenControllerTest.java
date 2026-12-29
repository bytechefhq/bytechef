/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.web.rest;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.security.web.authentication.AbstractApiKeyAuthenticationToken;
import com.bytechef.platform.webhook.facade.WorkflowTestVoiceSessionTokenFacade;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class WorkflowTestVoiceSessionTokenControllerTest {

    private static final long DEVELOPMENT_ORDINAL = 0L;
    private static final long PRODUCTION_ORDINAL = 2L;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testIssueTokenBindsTheRequestedEnvironment() {
        WorkflowTestVoiceSessionTokenFacade tokenFacade = mock(WorkflowTestVoiceSessionTokenFacade.class);

        new WorkflowTestVoiceSessionTokenController(tokenFacade).issueToken("wf-1", DEVELOPMENT_ORDINAL);

        verify(tokenFacade).issue("wf-1", DEVELOPMENT_ORDINAL);
    }

    @Test
    void testIssueTokenBindsTheEnvironmentOfAConfinedPrincipal() {
        AbstractApiKeyAuthenticationToken authentication = mock(AbstractApiKeyAuthenticationToken.class);

        when(authentication.fetchEnvironmentId()).thenReturn(Optional.of(PRODUCTION_ORDINAL));

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);

        WorkflowTestVoiceSessionTokenFacade tokenFacade = mock(WorkflowTestVoiceSessionTokenFacade.class);

        new WorkflowTestVoiceSessionTokenController(tokenFacade).issueToken("wf-1", DEVELOPMENT_ORDINAL);

        verify(tokenFacade).issue("wf-1", PRODUCTION_ORDINAL);
    }
}
