/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.facade;

import com.bytechef.ee.platform.user.domain.ScimGroupContent;
import com.bytechef.ee.platform.user.scim.exception.ScimBadRequestException;
import com.bytechef.ee.platform.user.scim.model.ScimGroupResource;
import com.bytechef.ee.platform.user.scim.model.ScimPatchOperation;
import com.bytechef.ee.platform.user.scim.model.ScimPatchRequest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ScimGroupPatchOperations {

    private static final String ADD = "add";
    private static final String DISPLAY_NAME = "displayName";
    private static final String EXTERNAL_ID = "externalId";
    private static final String GROUP_SCHEMA_PREFIX = ScimGroupResource.SCHEMA.toLowerCase(Locale.ROOT) + ":";
    private static final Set<String> IGNORED_ATTRIBUTES = Set.of("id", "meta", "schemas");
    private static final String MEMBERS = "members";
    private static final Pattern MEMBER_PATTERN = Pattern.compile(
        "members\\[\\s*value\\s+eq\\s+\"([^\"]*)\"\\s*]", Pattern.CASE_INSENSITIVE);
    private static final String REMOVE = "remove";
    private static final String REPLACE = "replace";

    private ScimGroupPatchOperations() {
    }

    static UnaryOperator<ScimGroupContent> parse(ScimPatchRequest scimPatchRequest) {
        List<ScimPatchOperation> scimPatchOperations = scimPatchRequest.operations();

        if (scimPatchOperations == null || scimPatchOperations.isEmpty()) {
            throw ScimBadRequestException.invalidSyntax("A PATCH request requires at least one operation");
        }

        List<Consumer<GroupState>> groupChanges = new ArrayList<>();

        for (ScimPatchOperation scimPatchOperation : scimPatchOperations) {
            if (scimPatchOperation == null || scimPatchOperation.operation() == null) {
                throw ScimBadRequestException.invalidSyntax("Every PATCH operation requires an \"op\"");
            }

            String operation = scimPatchOperation.operation();

            switch (operation.toLowerCase(Locale.ROOT)) {
                case ADD -> parseAddOrReplace(scimPatchOperation, false, groupChanges);
                case REPLACE -> parseAddOrReplace(scimPatchOperation, true, groupChanges);
                case REMOVE -> groupChanges.add(parseRemove(scimPatchOperation));
                default -> throw ScimBadRequestException.invalidSyntax("Unsupported PATCH operation: " + operation);
            }
        }

        return scimGroupContent -> {
            GroupState groupState = new GroupState(scimGroupContent);

            for (Consumer<GroupState> groupChange : groupChanges) {
                groupChange.accept(groupState);
            }

            return new ScimGroupContent(groupState.displayName, groupState.externalId, groupState.memberIds);
        };
    }

    private static void parseAddOrReplace(
        ScimPatchOperation scimPatchOperation, boolean replace, List<Consumer<GroupState>> groupChanges) {

        String path = scimPatchOperation.path();
        Object value = scimPatchOperation.value();

        if (path != null && !path.isBlank()) {
            groupChanges.add(toGroupChange(path, value, replace));

            return;
        }

        if (!(value instanceof Map<?, ?> valueMap)) {
            throw ScimBadRequestException.invalidSyntax(
                "A PATCH operation without a \"path\" requires an object \"value\"");
        }

        for (Map.Entry<?, ?> entry : valueMap.entrySet()) {
            String attributeName = String.valueOf(entry.getKey());

            if (!IGNORED_ATTRIBUTES.contains(attributeName.toLowerCase(Locale.ROOT))) {
                groupChanges.add(toGroupChange(attributeName, entry.getValue(), replace));
            }
        }
    }

    private static Consumer<GroupState> parseRemove(ScimPatchOperation scimPatchOperation) {
        String path = scimPatchOperation.path();

        if (path == null || path.isBlank()) {
            throw ScimBadRequestException.noTarget("A remove operation requires a \"path\"");
        }

        String attributePath = stripSchema(path);
        Matcher memberMatcher = MEMBER_PATTERN.matcher(attributePath);

        if (memberMatcher.matches()) {
            String memberId = memberMatcher.group(1);

            return groupState -> groupState.memberIds.remove(memberId);
        }

        return switch (attributePath.toLowerCase(Locale.ROOT)) {
            case "displayname" -> throw ScimBadRequestException.mutability(
                DISPLAY_NAME + " is required and cannot be removed");
            case "externalid" -> groupState -> groupState.externalId = null;
            case MEMBERS -> {
                Object value = scimPatchOperation.value();

                if (value == null) {
                    yield groupState -> groupState.memberIds.clear();
                }

                Set<String> memberIds = toMemberIds(value);

                yield groupState -> groupState.memberIds.removeAll(memberIds);
            }
            default -> throw createInvalidPathException(path);
        };
    }

    private static Consumer<GroupState> toGroupChange(String path, @Nullable Object value, boolean replace) {
        String attributePath = stripSchema(path);

        return switch (attributePath.toLowerCase(Locale.ROOT)) {
            case "displayname" -> {
                String displayName = ScimValues.checkGroupName(toSingleValue(DISPLAY_NAME, value));

                yield groupState -> groupState.displayName = displayName;
            }
            case "externalid" -> {
                String externalId = ScimValues.checkMaxLength(
                    EXTERNAL_ID, toSingleValue(EXTERNAL_ID, value), ScimValues.EXTERNAL_ID_MAX_LENGTH);

                yield groupState -> groupState.externalId = externalId;
            }
            case MEMBERS -> {
                Set<String> memberIds = value == null && replace ? Set.of() : toMemberIds(value);

                yield groupState -> {
                    if (replace) {
                        groupState.memberIds.clear();
                    }

                    groupState.memberIds.addAll(memberIds);
                };
            }
            default -> throw createInvalidPathException(path);
        };
    }

    private static ScimBadRequestException createInvalidPathException(String path) {
        return ScimBadRequestException.invalidPath("Unsupported PATCH path: " + path);
    }

    private static String stripSchema(String path) {
        String attributePath = path.strip();

        if (attributePath.regionMatches(true, 0, GROUP_SCHEMA_PREFIX, 0, GROUP_SCHEMA_PREFIX.length())) {
            return attributePath.substring(GROUP_SCHEMA_PREFIX.length());
        }

        return attributePath;
    }

    private static Set<String> toMemberIds(@Nullable Object value) {
        Collection<?> members = value instanceof Collection<?> collection ? collection
            : value == null ? null : List.of(value);

        if (members == null) {
            throw ScimBadRequestException.invalidValue(MEMBERS + " must be a list");
        }

        Set<String> memberIds = new HashSet<>();

        for (Object member : members) {
            if (!(member instanceof Map<?, ?> memberMap)) {
                throw ScimBadRequestException.invalidValue(MEMBERS + " must hold objects");
            }

            memberIds.add(
                ScimValues.toMemberId(
                    toSingleValue(MEMBERS, memberMap.get("value")), toSingleValue(MEMBERS, memberMap.get("$ref")),
                    toSingleValue(MEMBERS, memberMap.get("type"))));
        }

        return memberIds;
    }

    private static @Nullable String toSingleValue(String attributeName, @Nullable Object value) {
        if (value == null) {
            return null;
        }

        if (value instanceof Map<?, ?> || value instanceof Collection<?>) {
            throw ScimBadRequestException.invalidValue(attributeName + " must be a single value");
        }

        return String.valueOf(value);
    }

    private static final class GroupState {

        private String displayName;
        private @Nullable String externalId;
        private final Set<String> memberIds;

        private GroupState(ScimGroupContent scimGroupContent) {
            this.displayName = scimGroupContent.displayName();
            this.externalId = scimGroupContent.externalId();
            this.memberIds = new HashSet<>(scimGroupContent.memberIds());
        }
    }
}
