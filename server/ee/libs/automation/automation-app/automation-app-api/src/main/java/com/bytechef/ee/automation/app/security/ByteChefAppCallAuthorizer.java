/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppCallAuthorizer {

    AppPrincipal authorize(long appInstanceId);

    AppPrincipal authorizeWithoutCounting(long appInstanceId);
}
