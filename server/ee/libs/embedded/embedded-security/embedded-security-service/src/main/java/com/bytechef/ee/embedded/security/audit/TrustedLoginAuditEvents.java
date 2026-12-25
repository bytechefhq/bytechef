/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.audit;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class TrustedLoginAuditEvents {

    public static final String TRUSTED_LOGIN_CREATED = "TRUSTED_LOGIN_CREATED";
    public static final String TRUSTED_LOGIN_DELETED = "TRUSTED_LOGIN_DELETED";
    public static final String TRUSTED_LOGIN_UPDATED = "TRUSTED_LOGIN_UPDATED";

    private TrustedLoginAuditEvents() {
    }
}
