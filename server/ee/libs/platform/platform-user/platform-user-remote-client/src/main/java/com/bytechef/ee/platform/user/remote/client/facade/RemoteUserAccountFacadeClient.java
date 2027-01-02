/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.remote.client.facade;

import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.LinkedAccountDTO;
import com.bytechef.platform.user.facade.UserAccountFacade;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteUserAccountFacadeClient implements UserAccountFacade {

    @Override
    public void cancelEmailChange() {
        throw new UnsupportedOperationException();
    }

    @Override
    public User confirmEmailChange(String key) {
        throw new UnsupportedOperationException();
    }

    @Override
    public AdminUserDTO getAccount() {
        throw new UnsupportedOperationException();
    }

    @Override
    public LinkedAccountDTO getLinkedAccount() {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<PersistentToken> getSessions() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void invalidateSession(String series) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void resendEmailChange() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void unlinkProvider(String provider) {
        throw new UnsupportedOperationException();
    }

    @Override
    public User updateAccount(AdminUserDTO userDTO) {
        throw new UnsupportedOperationException();
    }
}
