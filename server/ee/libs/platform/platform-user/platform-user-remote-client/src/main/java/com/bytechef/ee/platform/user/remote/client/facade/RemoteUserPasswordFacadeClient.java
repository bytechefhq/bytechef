/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.remote.client.facade;

import com.bytechef.platform.user.facade.UserPasswordFacade;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteUserPasswordFacadeClient implements UserPasswordFacade {

    @Override
    public void changePassword(String currentPassword, String newPassword) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void completePasswordReset(String key, String newPassword) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void requestPasswordReset(String email) {
        throw new UnsupportedOperationException();
    }
}
