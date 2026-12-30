/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.audit;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class IdentityProviderScimKeyAuditMapper implements AuditMapper {

    private final IdentityProviderService identityProviderService;

    @SuppressFBWarnings("EI")
    public IdentityProviderScimKeyAuditMapper(IdentityProviderService identityProviderService) {
        this.identityProviderService = identityProviderService;
    }

    @Override
    public @Nullable Object capture(AuditInvocation auditInvocation) {
        long id = (Long) auditInvocation.requireArgument("id");

        return identityProviderService.fetchIdentityProvider(id)
            .map(IdentityProvider::getName)
            .orElse(null);
    }

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put("identityProviderId", String.valueOf(auditInvocation.requireArgument("id")));

        if (auditInvocation.captured() instanceof String name) {
            data.put("name", name);
        }

        return data;
    }
}
