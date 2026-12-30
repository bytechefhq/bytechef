/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.listener;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.security.domain.SigningKey;
import com.bytechef.ee.embedded.security.facade.SigningKeyFacade;
import com.bytechef.ee.embedded.security.service.SigningKeyService;
import com.bytechef.platform.user.event.UserDeletingEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SigningKeyUserDeletionListenerTest {

    private final SigningKeyFacade signingKeyFacade = mock(SigningKeyFacade.class);
    private final SigningKeyService signingKeyService = mock(SigningKeyService.class);

    private final SigningKeyUserDeletionListener signingKeyUserDeletionListener = new SigningKeyUserDeletionListener(
        signingKeyFacade, signingKeyService);

    @Test
    void testOnUserDeletingDeletesEachKeyThroughTheAuditedMethod() {
        SigningKey signingKey = mock(SigningKey.class);

        when(signingKey.getId()).thenReturn(5L);
        when(signingKeyService.getUserSigningKeys(7L)).thenReturn(List.of(signingKey));

        signingKeyUserDeletionListener.onUserDeleting(new UserDeletingEvent(7L));

        verify(signingKeyFacade).deleteDeletedUserSigningKey(5L);
    }
}
