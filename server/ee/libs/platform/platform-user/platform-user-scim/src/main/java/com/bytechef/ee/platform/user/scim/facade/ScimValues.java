/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.facade;

import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.scim.exception.ScimBadRequestException;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.util.UserIdentifierUtils;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.validator.routines.EmailValidator;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ScimValues {

    static final int EXTERNAL_ID_MAX_LENGTH = 255;

    static final int GROUP_NAME_MAX_LENGTH = 255;

    static final int NAME_MAX_LENGTH = 50;

    static final int USER_NAME_MAX_LENGTH = 255;

    private static final String DISPLAY_NAME = "displayName";
    private static final String EMAILS = "emails";
    private static final EmailValidator EMAIL_VALIDATOR = EmailValidator.getInstance();
    private static final String GROUP_MEMBER_ID_PREFIX = "Groups/";
    private static final String GROUP_MEMBER_TYPE = "Group";
    private static final Pattern GROUP_REF_PATTERN =
        Pattern.compile("(?:.*/)?Groups/[^/]+/?", Pattern.CASE_INSENSITIVE);
    private static final String USER_NAME = "userName";

    private ScimValues() {
    }

    static String checkEmail(String email) {
        String lowerCaseEmail = email.toLowerCase(Locale.ROOT);

        checkMaxLength(EMAILS, lowerCaseEmail, UserConstants.EMAIL_MAX_LENGTH);

        if (!EMAIL_VALIDATOR.isValid(lowerCaseEmail) || !UserIdentifierUtils.isSame(email, lowerCaseEmail)) {
            throw ScimBadRequestException.invalidValue(EMAILS + " must hold a valid email");
        }

        return lowerCaseEmail;
    }

    static String checkGroupName(@Nullable String value) {
        String displayName = checkRequired(DISPLAY_NAME, value);

        checkMaxLength(DISPLAY_NAME, displayName, GROUP_NAME_MAX_LENGTH);
        checkMaxLength(DISPLAY_NAME, ScimGroup.toDisplayNameKey(displayName), GROUP_NAME_MAX_LENGTH);

        return displayName;
    }

    static @Nullable String checkMaxLength(String attributeName, @Nullable String value, int maxLength) {
        if (value != null && value.codePointCount(0, value.length()) > maxLength) {
            throw ScimBadRequestException.invalidValue(
                attributeName + " must not be longer than " + maxLength + " characters");
        }

        return value;
    }

    static String checkRequired(String attributeName, @Nullable String value) {
        if (value == null || value.isBlank()) {
            throw ScimBadRequestException.invalidValue(attributeName + " is required");
        }

        return value;
    }

    static String checkUserName(@Nullable String value) {
        String userName = checkRequired(USER_NAME, value);

        checkMaxLength(USER_NAME, userName, USER_NAME_MAX_LENGTH);
        checkMaxLength(USER_NAME, userName.toLowerCase(Locale.ROOT), USER_NAME_MAX_LENGTH);

        if (!EMAIL_VALIDATOR.isValid(userName) ||
            !UserIdentifierUtils.isSame(userName, UserIdentifierUtils.normalize(userName))) {

            throw ScimBadRequestException.invalidValue(USER_NAME + " must be a valid email");
        }

        return userName;
    }

    static ScimBadRequestException createMissingMemberValueException() {
        return ScimBadRequestException.invalidValue("Every member requires a \"value\"");
    }

    static String toMemberId(@Nullable String value, @Nullable String ref, @Nullable String type) {
        if (value == null || value.isBlank()) {
            throw createMissingMemberValueException();
        }

        return isGroupMember(ref, type) ? GROUP_MEMBER_ID_PREFIX + value : value;
    }

    private static boolean isGroupMember(@Nullable String ref, @Nullable String type) {
        if (GROUP_MEMBER_TYPE.equalsIgnoreCase(type)) {
            return true;
        }

        if (ref == null) {
            return false;
        }

        Matcher matcher = GROUP_REF_PATTERN.matcher(ref);

        return matcher.matches();
    }
}
