/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.web.authentication.AbstractApiKeyAuthenticationToken;
import com.bytechef.platform.security.web.authentication.CredentialType;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class TestApiKeyAuthenticationToken extends AbstractApiKeyAuthenticationToken {

    private final PlatformType platformType;

    TestApiKeyAuthenticationToken(long apiKeyId, PlatformType platformType, long environmentId) {
        super(
            environmentId, new User("user@localhost.com", "", List.of(new SimpleGrantedAuthority("ROLE_USER"))),
            apiKeyId);

        this.platformType = platformType;
    }

    @Override
    public CredentialType getCredentialType() {
        return platformType == PlatformType.AUTOMATION
            ? CredentialType.AUTOMATION_API_KEY : CredentialType.EMBEDDED_API_KEY;
    }

    @Override
    public PlatformType getPlatformType() {
        return platformType;
    }
}
