/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.configuration.facade;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.configuration.dto.GitConfigurationDTO;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.credential.store.exception.CredentialNotFoundException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class GitConfigurationFacadeTest {

    private static final String KEY = "git.configuration";
    private static final long WORKSPACE_ID = 7L;

    private final PropertyService propertyService = mock(PropertyService.class);

    private final GitConfigurationFacade gitConfigurationFacade = new GitConfigurationFacadeImpl(propertyService);

    @Test
    void testSaveKeepsTheStoredPasswordWhenNoneIsGiven() {
        Property property = new Property();

        property.setValue(Map.of("url", "https://old.example.com", "username", "user", "password", "stored"));

        when(propertyService.fetchProperty(KEY, Scope.WORKSPACE, WORKSPACE_ID)).thenReturn(Optional.of(property));

        gitConfigurationFacade.save(
            new GitConfigurationDTO("https://new.example.com", "user", null), WORKSPACE_ID);

        verify(propertyService).save(
            KEY, Map.of("url", "https://new.example.com", "username", "user", "password", "stored"), Scope.WORKSPACE,
            WORKSPACE_ID);
    }

    @Test
    void testSaveWithAPasswordWorksWhenTheSecretIsMissing() {
        mockMissingSecret();

        gitConfigurationFacade.save(
            new GitConfigurationDTO("https://new.example.com", "user", "new"), WORKSPACE_ID);

        verify(propertyService).save(
            KEY, Map.of("url", "https://new.example.com", "username", "user", "password", "new"), Scope.WORKSPACE,
            WORKSPACE_ID);
    }

    @Test
    void testSaveWithoutAPasswordFailsWhenTheSecretIsMissing() {
        mockMissingSecret();

        GitConfigurationDTO gitConfigurationDTO = new GitConfigurationDTO("https://new.example.com", "user", null);

        assertThatThrownBy(() -> gitConfigurationFacade.save(gitConfigurationDTO, WORKSPACE_ID))
            .isInstanceOf(CredentialNotFoundException.class);

        verify(propertyService, never()).save(anyString(), any(), any(), anyLong());
    }

    private void mockMissingSecret() {
        when(propertyService.fetchProperty(KEY, Scope.WORKSPACE, WORKSPACE_ID))
            .thenThrow(new CredentialNotFoundException(CredentialStoreType.HASHICORP_VAULT, "missing-ref"));
    }
}
