/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.facade;

import com.bytechef.ee.embedded.security.domain.SigningKey;
import com.bytechef.platform.constant.PlatformType;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface SigningKeyFacade {
    String create(SigningKey signingKey, PlatformType type);

    void delete(long id);

    void deleteDeletedUserSigningKey(long id);

    SigningKey getSigningKey(long id);

    List<SigningKey> getSigningKeys(PlatformType type, long environmentId);

    SigningKey update(SigningKey signingKey);
}
