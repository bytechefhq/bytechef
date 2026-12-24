/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.facade;

import com.bytechef.ee.embedded.security.audit.TrustedLoginAuditEvents;
import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.service.TrustedLoginService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class TrustedLoginFacadeImpl implements TrustedLoginFacade {

    private final TrustedLoginService trustedLoginService;

    @SuppressFBWarnings("EI")
    public TrustedLoginFacadeImpl(TrustedLoginService trustedLoginService) {
        this.trustedLoginService = trustedLoginService;
    }

    @Override
    @Audited(event = TrustedLoginAuditEvents.TRUSTED_LOGIN_CREATED, data = {
        @AuditData(key = "trustedLoginId", value = "#trustedLogin.id"),
        @AuditData(key = "name", value = "#trustedLogin.name"),
        @AuditData(key = "environment", value = "#trustedLogin.environment"),
        @AuditData(key = "externalUserIdClaim", value = "#trustedLogin.externalUserIdClaim"),
        @AuditData(key = "issuerUri", value = "#trustedLogin.issuerUri")
    })
    @PreAuthorize("isTenantAdmin()")
    public TrustedLogin create(TrustedLogin trustedLogin) {
        return trustedLoginService.create(trustedLogin);
    }

    @Override
    @Audited(event = TrustedLoginAuditEvents.TRUSTED_LOGIN_DELETED, data = {
        @AuditData(key = "trustedLoginId", value = "#id")
    })
    @PreAuthorize("isTenantAdmin()")
    public void delete(long id) {
        trustedLoginService.getTrustedLogin(id);

        trustedLoginService.delete(id);
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    @Transactional(readOnly = true)
    public TrustedLogin getTrustedLogin(long id) {
        return trustedLoginService.getTrustedLogin(id);
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    @Transactional(readOnly = true)
    public List<TrustedLogin> getTrustedLogins(long environmentId) {
        return trustedLoginService.getTrustedLogins(environmentId);
    }

    @Override
    @Audited(event = TrustedLoginAuditEvents.TRUSTED_LOGIN_UPDATED, data = {
        @AuditData(key = "trustedLoginId", value = "#trustedLogin.id"),
        @AuditData(key = "name", value = "#trustedLogin.name"),
        @AuditData(key = "externalUserIdClaim", value = "#trustedLogin.externalUserIdClaim"),
        @AuditData(key = "issuerUri", value = "#trustedLogin.issuerUri")
    })
    @PreAuthorize("isTenantAdmin()")
    public TrustedLogin update(TrustedLogin trustedLogin) {
        return trustedLoginService.update(trustedLogin);
    }
}
