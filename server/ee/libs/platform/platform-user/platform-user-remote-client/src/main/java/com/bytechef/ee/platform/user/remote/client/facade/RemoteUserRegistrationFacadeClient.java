/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.remote.client.facade;

import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.dto.TenantUserDTO;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteUserRegistrationFacadeClient implements UserRegistrationFacade {

    @Override
    public void acceptInvitation(String key, String newPassword) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void activateRegistration(String key) {
        throw new UnsupportedOperationException();
    }

    @Override
    public TenantUserDTO linkSocialUser(SocialUserDTO socialUserDTO, String tenantId, String login) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void registerUser(AdminUserDTO userDTO, String password) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void sendActivationEmail(String email) {
        throw new UnsupportedOperationException();
    }

    @Override
    public TenantUserDTO signInSocialUser(SocialUserDTO socialUserDTO, boolean registration) {
        throw new UnsupportedOperationException();
    }
}
