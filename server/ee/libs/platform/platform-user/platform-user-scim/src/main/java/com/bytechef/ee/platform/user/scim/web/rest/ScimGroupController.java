/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.web.rest;

import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.domain.ScimGroupMember;
import com.bytechef.ee.platform.user.domain.ScimGroupUpdate;
import com.bytechef.ee.platform.user.scim.annotation.ConditionalOnScim;
import com.bytechef.ee.platform.user.scim.exception.ScimBadRequestException;
import com.bytechef.ee.platform.user.scim.facade.ScimGroupFacade;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser;
import com.bytechef.ee.platform.user.scim.filter.ScimGroupFilter;
import com.bytechef.ee.platform.user.scim.model.ScimGroupResource;
import com.bytechef.ee.platform.user.scim.model.ScimListResponse;
import com.bytechef.ee.platform.user.scim.model.ScimMember;
import com.bytechef.ee.platform.user.scim.model.ScimMeta;
import com.bytechef.ee.platform.user.scim.model.ScimPatchRequest;
import com.bytechef.ee.platform.user.scim.web.authentication.ScimClientAuthentication;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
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

    private static final String GROUP = "Group";
    private static final String MEMBERS = "members";

    private final ScimGroupFacade scimGroupFacade;

    @SuppressFBWarnings("EI")
    ScimGroupController(ScimGroupFacade scimGroupFacade) {
        this.scimGroupFacade = scimGroupFacade;
    }

    @GetMapping
    ResponseEntity<Object> listGroups(
        @RequestParam(defaultValue = "1") int startIndex,
        @RequestParam(defaultValue = "100") int count,
        @RequestParam(required = false) String filter,
        @RequestParam(required = false) String excludedAttributes) {

        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();
        boolean membersIncluded = isMembersIncluded(excludedAttributes);
        int normalizedStartIndex = ScimPagination.normalizeStartIndex(startIndex);
        int normalizedCount = ScimPagination.normalizeCount(count);

        if (filter != null && !filter.isBlank()) {
            ScimGroupFilter scimGroupFilter = ScimFilterParser.parseGroupFilter(filter);

            if (scimGroupFilter == null) {
                return ScimErrors.invalidFilter(filter);
            }

            ScimListResponse<ScimGroup> scimGroupListResponse = ScimListResponse.slice(
                scimGroupFacade.getGroups(identityProviderId, scimGroupFilter), normalizedStartIndex, normalizedCount);

            return ResponseEntity.ok(
                ScimListResponse.of(
                    toScimGroupResources(identityProviderId, scimGroupListResponse.resources(), membersIncluded),
                    scimGroupListResponse.totalResults(), normalizedStartIndex));
        }

        if (normalizedCount == 0) {
            return ResponseEntity.ok(
                ScimListResponse.of(
                    List.of(), scimGroupFacade.countGroups(identityProviderId), normalizedStartIndex));
        }

        Page<ScimGroup> scimGroupPage = scimGroupFacade.getGroups(
            identityProviderId, ScimOffsetPageRequest.of(normalizedStartIndex, normalizedCount));

        return ResponseEntity.ok(
            ScimListResponse.of(
                toScimGroupResources(identityProviderId, scimGroupPage.getContent(), membersIncluded),
                scimGroupPage.getTotalElements(), normalizedStartIndex));
    }

    @GetMapping("/{id}")
    ResponseEntity<Object> getGroup(
        @PathVariable String id, @RequestParam(required = false) String excludedAttributes) {

        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();

        Optional<ScimGroup> scimGroupOptional = toGroupId(id)
            .flatMap(groupId -> scimGroupFacade.fetchGroup(identityProviderId, groupId));

        return toResponse(identityProviderId, id, scimGroupOptional, isMembersIncluded(excludedAttributes));
    }

    @PostMapping
    ResponseEntity<Object> createGroup(@RequestBody ScimGroupResource scimGroupResource) {
        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();

        ScimGroupFacade.validate(scimGroupResource);

        ScimGroupUpdate scimGroupUpdate = scimGroupFacade.createGroup(identityProviderId, scimGroupResource);

        return ResponseEntity.status(HttpStatus.CREATED)
            .body(toScimGroupResource(identityProviderId, scimGroupUpdate.scimGroup(), true));
    }

    @PutMapping("/{id}")
    ResponseEntity<Object> replaceGroup(
        @PathVariable String id, @RequestBody ScimGroupResource scimGroupResource) {

        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();

        ScimGroupFacade.validate(scimGroupResource);

        Optional<ScimGroup> scimGroupOptional = toGroupId(id)
            .flatMap(groupId -> scimGroupFacade.replaceGroup(identityProviderId, groupId, scimGroupResource))
            .map(ScimGroupUpdate::scimGroup);

        return toResponse(identityProviderId, id, scimGroupOptional, true);
    }

    @PatchMapping("/{id}")
    ResponseEntity<Object> patchGroup(@PathVariable String id, @RequestBody ScimPatchRequest patchRequest) {
        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();

        ScimGroupFacade.validate(patchRequest);

        Optional<ScimGroupUpdate> scimGroupUpdateOptional = toGroupId(id)
            .flatMap(groupId -> scimGroupFacade.patchGroup(identityProviderId, groupId, patchRequest));

        if (scimGroupUpdateOptional.isEmpty()) {
            return ScimErrors.notFound(GROUP, id);
        }

        return ResponseEntity.noContent()
            .build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Object> deleteGroup(@PathVariable String id) {
        long identityProviderId = ScimClientAuthentication.getCurrentIdentityProviderId();

        boolean deleted = toGroupId(id)
            .map(groupId -> scimGroupFacade.deleteGroup(identityProviderId, groupId))
            .orElse(false);

        if (!deleted) {
            return ScimErrors.notFound(GROUP, id);
        }

        return ResponseEntity.noContent()
            .build();
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> handleAuthenticationException() {
        return ScimErrors.unauthorized();
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ResponseEntity<Object> handleConflict() {
        return ScimErrors.uniqueness("A group with the same displayName already exists");
    }

    @ExceptionHandler(ScimBadRequestException.class)
    ResponseEntity<Object> handleScimBadRequestException(ScimBadRequestException scimBadRequestException) {
        return ScimErrors.badRequest(scimBadRequestException);
    }

    private static boolean isMembersIncluded(@Nullable String excludedAttributes) {
        if (excludedAttributes == null) {
            return true;
        }

        for (String excludedAttribute : excludedAttributes.split(",")) {
            String attributeName = excludedAttribute.strip();

            if (MEMBERS.equalsIgnoreCase(attributeName) ||
                attributeName.equalsIgnoreCase(ScimGroupResource.SCHEMA + ":" + MEMBERS)) {

                return false;
            }
        }

        return true;
    }

    private static Optional<Long> toGroupId(String id) {
        try {
            Long groupId = Long.valueOf(id);

            return id.equals(groupId.toString()) ? Optional.of(groupId) : Optional.empty();
        } catch (NumberFormatException numberFormatException) {
            return Optional.empty();
        }
    }

    private ResponseEntity<Object> toResponse(
        long identityProviderId, String id, Optional<ScimGroup> scimGroupOptional, boolean membersIncluded) {

        if (scimGroupOptional.isEmpty()) {
            return ScimErrors.notFound(GROUP, id);
        }

        return ResponseEntity.ok(toScimGroupResource(identityProviderId, scimGroupOptional.get(), membersIncluded));
    }

    private ScimGroupResource toScimGroupResource(
        long identityProviderId, ScimGroup scimGroup, boolean membersIncluded) {

        List<ScimGroupResource> scimGroupResources = toScimGroupResources(
            identityProviderId, List.of(scimGroup), membersIncluded);

        return scimGroupResources.getFirst();
    }

    private List<ScimGroupResource> toScimGroupResources(
        long identityProviderId, List<ScimGroup> scimGroups, boolean membersIncluded) {

        if (!membersIncluded) {
            return scimGroups.stream()
                .map(scimGroup -> toScimGroupResource(scimGroup, null))
                .toList();
        }

        List<Long> ids = scimGroups.stream()
            .map(ScimGroup::getId)
            .toList();

        Map<Long, List<ScimMember>> scimMembers = scimGroupFacade.getMembers(identityProviderId, ids)
            .stream()
            .collect(
                Collectors.groupingBy(
                    ScimGroupMember::scimGroupId,
                    Collectors.mapping(ScimGroupController::toScimMember, Collectors.toList())));

        return scimGroups.stream()
            .map(scimGroup -> toScimGroupResource(
                scimGroup, scimMembers.getOrDefault(scimGroup.getId(), List.of())))
            .toList();
    }

    private static ScimGroupResource toScimGroupResource(
        ScimGroup scimGroup, @Nullable List<ScimMember> scimMembers) {

        ScimMeta scimMeta = new ScimMeta(
            GROUP, Objects.toString(scimGroup.getCreatedDate(), null),
            Objects.toString(scimGroup.getLastModifiedDate(), null), "/api/scim/v2/Groups/" + scimGroup.getId());

        return new ScimGroupResource(
            List.of(ScimGroupResource.SCHEMA), String.valueOf(scimGroup.getId()), scimGroup.getExternalId(),
            scimGroup.getDisplayName(), scimMembers, scimMeta);
    }

    private static ScimMember toScimMember(ScimGroupMember scimGroupMember) {
        return new ScimMember(String.valueOf(scimGroupMember.userId()), null, null, scimGroupMember.userName());
    }
}
