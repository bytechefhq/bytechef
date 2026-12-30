/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.web.rest;

import com.bytechef.ee.platform.user.scim.annotation.ConditionalOnScim;
import com.bytechef.ee.platform.user.scim.model.ScimListResponse;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SCIM 2.0 Group resource endpoints (RFC 7644 Section 3).
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController
@RequestMapping(path = "/api/scim/v2/Groups", produces = "application/scim+json")
@ConditionalOnScim
class ScimGroupController {

    private static final int FIRST_INDEX = 1;
    private static final String NOT_SUPPORTED = "Group provisioning is not supported";

    @GetMapping
    ResponseEntity<Object> listGroups() {
        return ResponseEntity.ok(ScimListResponse.of(List.of(), 0, FIRST_INDEX));
    }

    @GetMapping("/{id}")
    ResponseEntity<Object> getGroup(@PathVariable String id) {
        return ScimErrors.notFound("Group", id);
    }

    @PostMapping
    ResponseEntity<Object> createGroup() {
        return ScimErrors.notImplemented(NOT_SUPPORTED);
    }

    @PutMapping("/{id}")
    ResponseEntity<Object> replaceGroup() {
        return ScimErrors.notImplemented(NOT_SUPPORTED);
    }

    @PatchMapping("/{id}")
    ResponseEntity<Object> patchGroup() {
        return ScimErrors.notImplemented(NOT_SUPPORTED);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Object> deleteGroup() {
        return ScimErrors.notImplemented(NOT_SUPPORTED);
    }
}
