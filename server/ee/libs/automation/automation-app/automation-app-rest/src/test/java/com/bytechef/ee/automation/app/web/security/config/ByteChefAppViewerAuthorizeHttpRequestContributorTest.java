/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.security.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppViewerAuthorizeHttpRequestContributorTest {

    private static final String VIEWER_POLICY = "default-src 'none'; frame-src 'none'; "
        + "script-src 'self' 'unsafe-inline'; worker-src blob:; style-src 'self' 'unsafe-inline'; "
        + "img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self'; form-action 'none'; "
        + "base-uri 'none'; frame-ancestors 'self'";

    private final ByteChefAppViewerAuthorizeHttpRequestContributor contributor =
        new ByteChefAppViewerAuthorizeHttpRequestContributor();

    @Test
    void testViewerIsTheOnlyFrameablePage() {
        assertThat(contributor.getFrameablePermitAllRequestMatcherPaths()).containsExactly("/app-viewer.html");
        assertThat(contributor.getPermitAllRequestMatcherPaths()).isEmpty();
        assertThat(contributor.getApiPermitAllRequestMatcherPaths()).isEmpty();
    }

    @Test
    void testViewerGetsOneCompletePolicy() {
        assertThat(contributor.getContentSecurityPolicies()).containsExactly(entry("/app-viewer.html", VIEWER_POLICY));
    }

    @Test
    void testViewerLeavesTheFrameAncestorsToItsPolicy() {
        assertThat(contributor.getFrameAncestors()).isEmpty();
    }
}
