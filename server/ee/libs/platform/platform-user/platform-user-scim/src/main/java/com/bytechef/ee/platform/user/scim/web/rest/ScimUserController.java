/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.web.rest;

import com.bytechef.ee.platform.user.scim.annotation.ConditionalOnScim;
import com.bytechef.ee.platform.user.scim.exception.ScimBadRequestException;
import com.bytechef.ee.platform.user.scim.facade.ScimUserFacade;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser.ScimFilter;
import com.bytechef.ee.platform.user.scim.model.ScimEmail;
import com.bytechef.ee.platform.user.scim.model.ScimListResponse;
import com.bytechef.ee.platform.user.scim.model.ScimMeta;
import com.bytechef.ee.platform.user.scim.model.ScimName;
import com.bytechef.ee.platform.user.scim.model.ScimPatchRequest;
import com.bytechef.ee.platform.user.scim.model.ScimUser;
import com.bytechef.ee.platform.user.scim.web.authentication.ScimClientAuthentication;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.exception.IdentityProviderConflictException;
import com.bytechef.platform.user.exception.LastActiveAdminException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * SCIM 2.0 User resource endpoints (RFC 7644 Section 3).
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController
@RequestMapping(path = "/api/scim/v2/Users", produces = "application/scim+json")
@ConditionalOnScim
class ScimUserController {

    private static final String USER = "User";

    private final ScimUserFacade scimUserFacade;

    @SuppressFBWarnings("EI")
    ScimUserController(ScimUserFacade scimUserFacade) {
        this.scimUserFacade = scimUserFacade;
    }

    @GetMapping
    ResponseEntity<Object> listUsers(
        @RequestParam(defaultValue = "1") int startIndex,
        @RequestParam(defaultValue = "100") int count,
        @RequestParam(required = false) String filter) {

        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();
        int normalizedStartIndex = ScimPagination.normalizeStartIndex(startIndex);
        int normalizedCount = ScimPagination.normalizeCount(count);

        if (filter != null && !filter.isBlank()) {
            ScimFilter scimFilter = ScimFilterParser.parse(filter);

            if (scimFilter == null) {
                return ScimErrors.invalidFilter(filter);
            }

            List<ScimUser> scimUsers = toScimUsers(scimUserFacade.getUsers(identityProviderId, scimFilter));

            return ResponseEntity.ok(ScimListResponse.slice(scimUsers, normalizedStartIndex, normalizedCount));
        }

        if (normalizedCount == 0) {
            return ResponseEntity.ok(
                ScimListResponse.of(List.of(), scimUserFacade.countUsers(identityProviderId), normalizedStartIndex));
        }

        Page<User> userPage = scimUserFacade.getUsers(
            identityProviderId, ScimOffsetPageRequest.of(normalizedStartIndex, normalizedCount));

        return ResponseEntity.ok(
            ScimListResponse.of(
                toScimUsers(userPage.getContent()), userPage.getTotalElements(), normalizedStartIndex));
    }

    @GetMapping("/{id}")
    ResponseEntity<Object> getUser(@PathVariable long id) {
        return toResponse(id, scimUserFacade.fetchUser(ScimClientAuthentication.getCurrentIdentityProviderId(), id));
    }

    @PostMapping
    ResponseEntity<ScimUser> createUser(@RequestBody ScimUser scimUser) {
        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();

        ScimUserFacade.validate(scimUser);

        User createdUser = scimUserFacade.createUser(identityProviderId, scimUser);

        return ResponseEntity.status(HttpStatus.CREATED)
            .body(toScimUser(createdUser));
    }

    @PutMapping("/{id}")
    ResponseEntity<Object> replaceUser(@PathVariable long id, @RequestBody ScimUser scimUser) {
        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();

        ScimUserFacade.validate(scimUser);

        Optional<User> userOptional = scimUserFacade.fetchUser(identityProviderId, id)
            .flatMap(user -> ScimUserFacade.isDeactivation(user, scimUser)
                ? scimUserFacade.deactivateUser(identityProviderId, id, scimUser)
                : scimUserFacade.replaceUser(identityProviderId, id, scimUser));

        return toResponse(id, userOptional);
    }

    @PatchMapping("/{id}")
    ResponseEntity<Object> patchUser(@PathVariable long id, @RequestBody ScimPatchRequest patchRequest) {
        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();

        ScimUserFacade.validate(patchRequest);

        Optional<User> userOptional = scimUserFacade.fetchUser(identityProviderId, id)
            .flatMap(user -> ScimUserFacade.isDeactivation(user, patchRequest)
                ? scimUserFacade.deactivateUser(identityProviderId, id, patchRequest)
                : scimUserFacade.patchUser(identityProviderId, id, patchRequest));

        return toResponse(id, userOptional);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Object> deleteUser(@PathVariable long id) {
        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();

        Optional<User> userOptional = scimUserFacade.fetchUser(identityProviderId, id);

        if (userOptional.isPresent()) {
            User user = userOptional.get();

            if (user.isActivated()) {
                userOptional = scimUserFacade.deactivateUser(identityProviderId, id);
            }
        }

        if (userOptional.isEmpty()) {
            return ScimErrors.notFound(USER, String.valueOf(id));
        }

        return ResponseEntity.noContent()
            .build();
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> handleAuthenticationException() {
        return ScimErrors.unauthorized();
    }

    @ExceptionHandler({
        DuplicateKeyException.class, EmailAlreadyUsedException.class, IdentityProviderConflictException.class
    })
    ResponseEntity<Object> handleConflict() {
        return ScimErrors.uniqueness("A user with the same userName or email already exists");
    }

    @ExceptionHandler(LastActiveAdminException.class)
    ResponseEntity<Object> handleLastActiveAdminException(LastActiveAdminException lastActiveAdminException) {
        return ScimErrors.forbidden(lastActiveAdminException.getMessage());
    }

    @ExceptionHandler(ScimBadRequestException.class)
    ResponseEntity<Object> handleScimBadRequestException(ScimBadRequestException scimBadRequestException) {
        return ScimErrors.badRequest(scimBadRequestException);
    }

    private static ResponseEntity<Object> toResponse(long id, Optional<User> userOptional) {
        if (userOptional.isEmpty()) {
            return ScimErrors.notFound(USER, String.valueOf(id));
        }

        return ResponseEntity.ok(toScimUser(userOptional.get()));
    }

    private static List<ScimUser> toScimUsers(List<User> users) {
        return users.stream()
            .map(ScimUserController::toScimUser)
            .toList();
    }

    private static ScimUser toScimUser(User user) {
        ScimName scimName = new ScimName(
            ((user.getFirstName() != null ? user.getFirstName() : "") + " " +
                (user.getLastName() != null ? user.getLastName() : "")).trim(),
            user.getLastName(), user.getFirstName());

        List<ScimEmail> emails = List.of();

        if (user.getEmail() != null) {
            emails = List.of(new ScimEmail(user.getEmail(), "work", true));
        }

        ScimMeta meta = new ScimMeta(
            USER,
            user.getCreatedDate() != null ? user.getCreatedDate()
                .toString() : null,
            user.getLastModifiedDate() != null ? user.getLastModifiedDate()
                .toString() : null,
            "/api/scim/v2/Users/" + user.getId());

        return new ScimUser(
            List.of(ScimUser.SCHEMA), String.valueOf(user.getId()), user.getExternalId(), user.getScimUserName(),
            scimName,
            scimName.formatted(), emails, user.isActivated(), List.of(), meta);
    }
}
