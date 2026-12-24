/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.remote.client.facade;

import com.bytechef.platform.user.dto.MfaSetupDTO;
import com.bytechef.platform.user.facade.UserMfaFacade;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteUserMfaFacadeClient implements UserMfaFacade {

    @Override
    public void disableMfa(String code, String password) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void enableMfa(String code) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isMfaEnabled() {
        throw new UnsupportedOperationException();
    }

    @Override
    public MfaSetupDTO setupMfa() {
        throw new UnsupportedOperationException();
    }
}
