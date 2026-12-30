/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.facade;

import com.bytechef.ee.embedded.security.audit.SigningKeyAuditEvents;
import com.bytechef.ee.embedded.security.domain.SigningKey;
import com.bytechef.ee.embedded.security.service.SigningKeyService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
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
public class SigningKeyFacadeImpl implements SigningKeyFacade {

    private final SigningKeyService signingKeyService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public SigningKeyFacadeImpl(SigningKeyService signingKeyService, UserService userService) {
        this.signingKeyService = signingKeyService;
        this.userService = userService;
    }

    @Override
    @Audited(event = SigningKeyAuditEvents.SIGNING_KEY_CREATED, data = {
        @AuditData(key = "signingKeyId", value = "#signingKey.id"),
        @AuditData(key = "name", value = "#signingKey.name"),
        @AuditData(key = "environment", value = "#signingKey.environment"),
        @AuditData(key = "type", value = "#type")
    })
    @PreAuthorize("#type == T(com.bytechef.platform.constant.PlatformType).EMBEDDED "
        + "? hasEmbeddedScopeInEnvironment('EMBEDDED_SETTINGS_MANAGE', #signingKey.environment) : isTenantAdmin()")
    public String create(SigningKey signingKey, PlatformType type) {
        User user = userService.getCurrentUser();

        signingKey.setType(type);
        signingKey.setUserId(user.getId());

        return signingKeyService.create(signingKey);
    }

    @Override
    @Audited(event = SigningKeyAuditEvents.SIGNING_KEY_DELETED, data = {
        @AuditData(key = "signingKeyId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'SigningKey', 'EMBEDDED_SETTINGS_MANAGE')")
    public void delete(long id) {
        signingKeyService.getSigningKey(id);

        signingKeyService.delete(id);
    }

    @Override
    @Audited(event = SigningKeyAuditEvents.SIGNING_KEY_DELETED, data = {
        @AuditData(key = "signingKeyId", value = "#id")
    })
    public void deleteDeletedUserSigningKey(long id) {
        signingKeyService.delete(id);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'SigningKey', 'EMBEDDED_SETTINGS_MANAGE')")
    public SigningKey getSigningKey(long id) {
        return signingKeyService.getSigningKey(id);
    }

    @Override
    @PreAuthorize("#type == T(com.bytechef.platform.constant.PlatformType).EMBEDDED "
        + "? hasEmbeddedScopeInEnvironmentId('EMBEDDED_SETTINGS_MANAGE', #environmentId) : isTenantAdmin()")
    public List<SigningKey> getSigningKeys(PlatformType type, long environmentId) {
        return signingKeyService.getSigningKeys(type, environmentId);
    }

    @Override
    @Audited(event = SigningKeyAuditEvents.SIGNING_KEY_UPDATED, data = {
        @AuditData(key = "signingKeyId", value = "#signingKey.id"),
        @AuditData(key = "name", value = "#signingKey.name")
    })
    @PreAuthorize("hasPermission(#signingKey.id, 'SigningKey', 'EMBEDDED_SETTINGS_MANAGE')")
    public SigningKey update(SigningKey signingKey) {
        return signingKeyService.update(signingKey);
    }
}
