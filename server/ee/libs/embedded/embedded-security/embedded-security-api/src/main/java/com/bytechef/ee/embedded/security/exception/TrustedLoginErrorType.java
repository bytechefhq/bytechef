/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.exception;

import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TrustedLoginErrorType extends AbstractErrorType {

    public static final TrustedLoginErrorType INVALID_ISSUER_URI = new TrustedLoginErrorType(100);
    public static final TrustedLoginErrorType EXTERNAL_USER_ID_CLAIM_REQUIRED = new TrustedLoginErrorType(101);
    public static final TrustedLoginErrorType ISSUER_ALREADY_TRUSTED = new TrustedLoginErrorType(102);

    private TrustedLoginErrorType(int errorKey) {
        super(TrustedLogin.class, errorKey);
    }
}
