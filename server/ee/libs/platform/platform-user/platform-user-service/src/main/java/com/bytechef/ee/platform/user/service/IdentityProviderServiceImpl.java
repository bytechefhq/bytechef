/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.service;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.event.ScimGroupsChangedEvent;
import com.bytechef.ee.platform.user.repository.IdentityProviderRepository;
import com.bytechef.ee.platform.user.util.ScimKeyUtils;
import com.bytechef.encryption.Encryption;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.util.UserIdentifierUtils;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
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
public class IdentityProviderServiceImpl implements IdentityProviderService {

    private static final String OIDC_IDENTITY_PROVIDER = "an OIDC identity provider";
    private static final String SAML_IDENTITY_PROVIDER = "a SAML identity provider";

    private final ApplicationEventPublisher applicationEventPublisher;
    private final Encryption encryption;
    private final IdentityProviderRepository identityProviderRepository;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public IdentityProviderServiceImpl(
        ApplicationEventPublisher applicationEventPublisher, Encryption encryption,
        IdentityProviderRepository identityProviderRepository, UserService userService) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.encryption = encryption;
        this.identityProviderRepository = identityProviderRepository;
        this.userService = userService;
    }

    @Override
    public IdentityProvider create(IdentityProvider identityProvider) {
        validate(identityProvider);

        String clientSecret = identityProvider.getClientSecret();

        if (StringUtils.isNotEmpty(clientSecret)) {
            identityProvider.setClientSecret(encryption.encrypt(clientSecret));
        }

        return identityProviderRepository.save(identityProvider);
    }

    @Override
    public void delete(long id) {
        userService.unbindIdentityProvider(id);

        identityProviderRepository.deleteById(id);

        applicationEventPublisher.publishEvent(new ScimGroupsChangedEvent(id, true));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IdentityProvider> fetchByDomain(String emailDomain) {
        return identityProviderRepository.findByDomain(UserIdentifierUtils.normalize(emailDomain));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IdentityProvider> fetchByName(String name) {
        return identityProviderRepository.findByNameIgnoreCase(name);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IdentityProvider> fetchByScimKey(String scimKey) {
        return identityProviderRepository.findByScimKeyHash(ScimKeyUtils.hash(scimKey));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IdentityProvider> fetchIdentityProvider(long id) {
        return identityProviderRepository.findById(id);
    }

    @Override
    public String generateScimKey(long id) {
        String scimKey = ScimKeyUtils.createKey(TenantContext.getCurrentTenantId());

        updateScimKeyHash(id, ScimKeyUtils.hash(scimKey));

        return scimKey;
    }

    @Override
    @Transactional(readOnly = true)
    public IdentityProvider getIdentityProvider(long id) {
        return identityProviderRepository.findById(id)
            .orElseThrow(() -> new NoSuchElementException("Identity provider not found: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<IdentityProvider> getIdentityProviders() {
        return identityProviderRepository.findAll();
    }

    @Override
    public void revokeScimKey(long id) {
        updateScimKeyHash(id, null);
    }

    @Override
    public IdentityProvider update(IdentityProvider identityProvider) {
        IdentityProvider existingIdentityProvider = getIdentityProvider(identityProvider.getId());

        String clientSecret = identityProvider.getClientSecret();

        if (clientSecret != null && !clientSecret.isEmpty()) {
            identityProvider.setClientSecret(encryption.encrypt(clientSecret));
        } else {
            identityProvider.setClientSecret(existingIdentityProvider.getClientSecret());
        }

        validate(identityProvider);

        identityProviderRepository.save(identityProvider);

        return getIdentityProvider(identityProvider.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public String getDecryptedClientSecret(IdentityProvider identityProvider) {
        return encryption.decrypt(identityProvider.getClientSecret());
    }

    private void updateScimKeyHash(long id, @Nullable String scimKeyHash) {
        if (identityProviderRepository.updateScimKeyHash(id, scimKeyHash) == 0) {
            throw new NoSuchElementException("Identity provider not found: " + id);
        }
    }

    private static void checkRequired(@Nullable String value, String name, String identityProviderDescription) {
        if (StringUtils.isBlank(value)) {
            throw new IllegalArgumentException(name + " is required for " + identityProviderDescription);
        }
    }

    private static void validate(IdentityProvider identityProvider) {
        if (UserConstants.AUTH_PROVIDER_SAML.equals(identityProvider.getType())) {
            checkRequired(identityProvider.getMetadataUri(), "metadataUri", SAML_IDENTITY_PROVIDER);

            return;
        }

        checkRequired(identityProvider.getClientId(), "clientId", OIDC_IDENTITY_PROVIDER);
        checkRequired(identityProvider.getClientSecret(), "clientSecret", OIDC_IDENTITY_PROVIDER);
        checkRequired(identityProvider.getIssuerUri(), "issuerUri", OIDC_IDENTITY_PROVIDER);
    }
}
