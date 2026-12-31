/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppStreamAccess {

    String USER_TOKEN_HEADER = "X-ByteChef-User-Token";

    boolean isAllowed(AppPrincipal appPrincipal, @Nullable String userToken);
}
