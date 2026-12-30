/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * SCIM 2.0 Group resource (RFC 7643 Section 4.2).
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@SuppressFBWarnings("EI")
public record ScimGroupResource(
    List<String> schemas,
    @Nullable String id,
    @Nullable String externalId,
    String displayName,
    @Nullable List<ScimMember> members,
    @Nullable ScimMeta meta) {

    public static final String SCHEMA = "urn:ietf:params:scim:schemas:core:2.0:Group";
}
