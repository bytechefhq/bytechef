/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.security;

import com.bytechef.ai.agent.security.AgentAccessRestriction;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentication;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class EmbeddedConnectedUserAccessRestriction implements AgentAccessRestriction {

    @Override
    public boolean isRestricted(@Nullable Authentication authentication) {
        return authentication instanceof ConnectedUserAuthentication;
    }
}
