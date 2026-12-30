/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.listener;

import com.bytechef.ee.embedded.security.domain.SigningKey;
import com.bytechef.ee.embedded.security.facade.SigningKeyFacade;
import com.bytechef.ee.embedded.security.service.SigningKeyService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.event.UserDeletingEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class SigningKeyUserDeletionListener {

    private final SigningKeyFacade signingKeyFacade;
    private final SigningKeyService signingKeyService;

    @SuppressFBWarnings("EI")
    public SigningKeyUserDeletionListener(SigningKeyFacade signingKeyFacade, SigningKeyService signingKeyService) {
        this.signingKeyFacade = signingKeyFacade;
        this.signingKeyService = signingKeyService;
    }

    @EventListener
    public void onUserDeleting(UserDeletingEvent userDeletingEvent) {
        for (SigningKey signingKey : signingKeyService.getUserSigningKeys(userDeletingEvent.userId())) {
            signingKeyFacade.deleteDeletedUserSigningKey(signingKey.getId());
        }
    }
}
