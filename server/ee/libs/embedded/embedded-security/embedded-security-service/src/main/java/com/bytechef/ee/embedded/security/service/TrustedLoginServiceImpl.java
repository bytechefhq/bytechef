/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.service;

import com.bytechef.commons.util.UrlValidationException;
import com.bytechef.commons.util.UrlValidatorUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.exception.TrustedLoginErrorType;
import com.bytechef.ee.embedded.security.repository.TrustedLoginRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URI;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class TrustedLoginServiceImpl implements TrustedLoginService {

    private final Set<String> allowedHosts;
    private final TrustedLoginRepository trustedLoginRepository;

    @SuppressFBWarnings("EI")
    public TrustedLoginServiceImpl(
        ApplicationProperties applicationProperties, TrustedLoginRepository trustedLoginRepository) {

        this.allowedHosts = Set.copyOf(
            applicationProperties.getOauth2()
                .getDiscovery()
                .getAllowedPrivateHosts());
        this.trustedLoginRepository = trustedLoginRepository;
    }

    @Override
    public TrustedLogin create(TrustedLogin trustedLogin) {
        Assert.notNull(trustedLogin, "'trustedLogin' must not be null");
        Assert.isTrue(trustedLogin.getId() == null, "'id' must be null");
        Assert.hasText(trustedLogin.getName(), "'name' must not be empty");

        return save(trustedLogin);
    }

    @Override
    public void delete(long id) {
        trustedLoginRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TrustedLogin> fetchTrustedLogin(String issuerUri, long environmentId) {
        return trustedLoginRepository.findByIssuerUriAndEnvironment(issuerUri, (int) environmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public TrustedLogin getTrustedLogin(long id) {
        return trustedLoginRepository.findById(id)
            .orElseThrow(() -> new NoSuchElementException("Trusted login not found for id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TrustedLogin> getTrustedLogins(long environmentId) {
        return trustedLoginRepository.findAllByEnvironmentOrderByName((int) environmentId);
    }

    @Override
    public TrustedLogin update(TrustedLogin trustedLogin) {
        Assert.notNull(trustedLogin, "'trustedLogin' must not be null");
        Assert.hasText(trustedLogin.getName(), "'name' must not be empty");

        TrustedLogin curTrustedLogin = getTrustedLogin(Validate.notNull(trustedLogin.getId(), "id"));

        curTrustedLogin.setExternalUserIdClaim(trustedLogin.getExternalUserIdClaim());
        curTrustedLogin.setIssuerUri(trustedLogin.getIssuerUri());
        curTrustedLogin.setName(trustedLogin.getName());

        return save(curTrustedLogin);
    }

    private TrustedLogin save(TrustedLogin trustedLogin) {
        validateIssuerUri(trustedLogin.getIssuerUri());

        if (StringUtils.isBlank(trustedLogin.getExternalUserIdClaim())) {
            throw new ConfigurationException(
                "Enter the token claim that holds the external user id",
                TrustedLoginErrorType.EXTERNAL_USER_ID_CLAIM_REQUIRED);
        }

        try {
            return trustedLoginRepository.save(trustedLogin);
        } catch (DuplicateKeyException duplicateKeyException) {
            throw new ConfigurationException(
                "This issuer is already trusted in this environment", duplicateKeyException,
                TrustedLoginErrorType.ISSUER_ALREADY_TRUSTED);
        }
    }

    private void validateIssuerUri(String issuerUri) {
        try {
            UrlValidatorUtils.validate(issuerUri, allowedHosts, true);
        } catch (UrlValidationException urlValidationException) {
            throw new ConfigurationException(
                "This issuer address can't be used: " + urlValidationException.getMessage(), urlValidationException,
                TrustedLoginErrorType.INVALID_ISSUER_URI);
        }

        URI uri = URI.create(issuerUri);

        if (uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getRawUserInfo() != null) {
            throw new ConfigurationException(
                "This issuer address can't be used: it must not have a query, a fragment or credentials",
                TrustedLoginErrorType.INVALID_ISSUER_URI);
        }
    }
}
