/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.remote.grpc.security;

import io.grpc.Metadata;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;

/**
 * @version ee
 */
public interface RemotePrincipalCodec {

    String getPrincipalKind();

    boolean supports(Authentication authentication);

    boolean encode(Authentication authentication, Metadata metadata);

    @Nullable
    Authentication decode(String login, Metadata metadata);
}
