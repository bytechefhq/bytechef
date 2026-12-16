/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.web.rest.mapper;

import com.bytechef.ee.embedded.configuration.web.rest.model.ConnectionModel.CredentialStoreTypeEnum;
import com.bytechef.platform.credential.store.CredentialStoreType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class CredentialStoreTypeMapper {

    private CredentialStoreTypeMapper() {
    }

    public static CredentialStoreTypeEnum mapToCredentialStoreTypeEnum(CredentialStoreType credentialStoreType) {
        if (credentialStoreType == null) {
            return null;
        }

        return CredentialStoreTypeEnum.valueOf(credentialStoreType.name());
    }

    public static CredentialStoreType mapToCredentialStoreType(CredentialStoreTypeEnum credentialStoreTypeEnum) {
        if (credentialStoreTypeEnum == null) {
            return null;
        }

        return CredentialStoreType.valueOf(credentialStoreTypeEnum.name());
    }
}
