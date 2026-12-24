/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.facade;

import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface TrustedLoginFacade {

    TrustedLogin create(TrustedLogin trustedLogin);

    void delete(long id);

    TrustedLogin getTrustedLogin(long id);

    List<TrustedLogin> getTrustedLogins(long environmentId);

    TrustedLogin update(TrustedLogin trustedLogin);
}
