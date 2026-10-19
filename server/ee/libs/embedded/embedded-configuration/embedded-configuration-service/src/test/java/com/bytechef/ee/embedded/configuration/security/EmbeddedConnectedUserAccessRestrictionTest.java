/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentication;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedConnectedUserAccessRestrictionTest {

    private final EmbeddedConnectedUserAccessRestriction embeddedConnectedUserAccessRestriction =
        new EmbeddedConnectedUserAccessRestriction();

    @Test
    void testIsRestricted() {
        assertThat(embeddedConnectedUserAccessRestriction.isRestricted(new ConnectedUserAuthenticationToken()))
            .isTrue();
        assertThat(
            embeddedConnectedUserAccessRestriction.isRestricted(
                new UsernamePasswordAuthenticationToken("someone@localhost.com", null, List.of())))
                    .isFalse();
        assertThat(embeddedConnectedUserAccessRestriction.isRestricted(null)).isFalse();
    }

    private static final class ConnectedUserAuthenticationToken extends UsernamePasswordAuthenticationToken
        implements ConnectedUserAuthentication {

        private ConnectedUserAuthenticationToken() {
            super("someone@localhost.com", "", List.of());
        }

        @Override
        public long connectedUserId() {
            return 1L;
        }

        @Override
        public String externalUserId() {
            return (String) getPrincipal();
        }

        @Override
        public long environmentId() {
            return 0L;
        }
    }
}
