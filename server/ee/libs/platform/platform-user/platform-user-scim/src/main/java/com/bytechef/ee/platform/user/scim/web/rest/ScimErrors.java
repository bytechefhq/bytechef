/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.web.rest;

import com.bytechef.ee.platform.user.scim.exception.ScimBadRequestException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ScimErrors {

    static final String ERROR_SCHEMA = "urn:ietf:params:scim:api:messages:2.0:Error";
    static final MediaType SCIM_JSON = MediaType.parseMediaType("application/scim+json");
    static final String INVALID_FILTER = "invalidFilter";
    static final String UNIQUENESS = "uniqueness";

    private ScimErrors() {
    }

    static ResponseEntity<Object> badRequest(ScimBadRequestException scimBadRequestException) {
        return error(
            HttpStatus.BAD_REQUEST, scimBadRequestException.getScimType(), scimBadRequestException.getMessage());
    }

    static ResponseEntity<Object> forbidden(String detail) {
        return error(HttpStatus.FORBIDDEN, null, detail);
    }

    static ResponseEntity<Object> invalidFilter(String filter) {
        return error(HttpStatus.BAD_REQUEST, INVALID_FILTER, "Unsupported filter expression: " + filter);
    }

    static ResponseEntity<Object> notFound(String resourceType, String id) {
        return error(HttpStatus.NOT_FOUND, null, resourceType + " " + id + " not found");
    }

    static ResponseEntity<Object> notImplemented(String detail) {
        return error(HttpStatus.NOT_IMPLEMENTED, null, detail);
    }

    static ResponseEntity<Object> unauthorized() {
        return error(HttpStatus.UNAUTHORIZED, null, "Only a SCIM client can use this address");
    }

    static ResponseEntity<Object> uniqueness(String detail) {
        return error(HttpStatus.CONFLICT, UNIQUENESS, detail);
    }

    private static ResponseEntity<Object> error(HttpStatus httpStatus, @Nullable String scimType, String detail) {
        Map<String, Object> body = new LinkedHashMap<>();

        body.put("schemas", List.of(ERROR_SCHEMA));

        if (scimType != null) {
            body.put("scimType", scimType);
        }

        body.put("detail", detail);
        body.put("status", String.valueOf(httpStatus.value()));

        return ResponseEntity.status(httpStatus)
            .contentType(SCIM_JSON)
            .body(body);
    }
}
