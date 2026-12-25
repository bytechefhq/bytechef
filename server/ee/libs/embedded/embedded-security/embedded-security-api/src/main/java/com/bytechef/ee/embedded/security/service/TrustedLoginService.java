/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.service;

import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface TrustedLoginService {

    TrustedLogin create(TrustedLogin trustedLogin);

    void delete(long id);

    Optional<TrustedLogin> fetchTrustedLogin(String issuerUri, long environmentId);

    TrustedLogin getTrustedLogin(long id);

    List<TrustedLogin> getTrustedLogins(long environmentId);

    /**
     * Changes everything but the environment, which stays the one the login was created in.
     */
    TrustedLogin update(TrustedLogin trustedLogin);
}
