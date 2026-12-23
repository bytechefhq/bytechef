/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.credential.store.exception;

import com.bytechef.exception.AbstractErrorType;
import com.bytechef.platform.credential.store.CredentialStore;

/**
 * @author Ivica Cardic
 */
public class CredentialStoreErrorType extends AbstractErrorType {

    public static final CredentialStoreErrorType READ_ONLY_CREDENTIAL_STORE = new CredentialStoreErrorType(100);
    public static final CredentialStoreErrorType CREDENTIAL_NOT_FOUND = new CredentialStoreErrorType(101);
    public static final CredentialStoreErrorType INVALID_CREDENTIAL_REF = new CredentialStoreErrorType(102);
    public static final CredentialStoreErrorType INVALID_CREDENTIAL = new CredentialStoreErrorType(103);

    private CredentialStoreErrorType(int errorKey) {
        super(CredentialStore.class, errorKey);
    }
}
