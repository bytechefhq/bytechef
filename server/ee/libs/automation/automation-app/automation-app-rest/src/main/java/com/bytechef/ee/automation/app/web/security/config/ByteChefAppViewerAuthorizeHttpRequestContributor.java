/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.security.config;

import com.bytechef.ee.automation.app.dto.PortalAppInstanceDTO;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.web.config.AuthorizeHttpRequestContributor;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppViewerAuthorizeHttpRequestContributor implements AuthorizeHttpRequestContributor {

    private static final String VIEWER_POLICY = "default-src 'none'; frame-src 'none'; "
        + "script-src 'self' 'unsafe-inline'; worker-src blob:; style-src 'self' 'unsafe-inline'; "
        + "img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self'; form-action 'none'; "
        + "base-uri 'none'; frame-ancestors 'self'";

    @Override
    public Map<String, String> getContentSecurityPolicies() {
        return Map.of(PortalAppInstanceDTO.VIEWER_PATH, VIEWER_POLICY);
    }

    @Override
    public List<String> getFrameablePermitAllRequestMatcherPaths() {
        return List.of(PortalAppInstanceDTO.VIEWER_PATH);
    }
}
