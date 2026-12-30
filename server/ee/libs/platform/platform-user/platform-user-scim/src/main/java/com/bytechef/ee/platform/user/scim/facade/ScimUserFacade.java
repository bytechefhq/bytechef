/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.facade;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.scim.annotation.ConditionalOnScim;
import com.bytechef.ee.platform.user.scim.audit.ScimUserAuditEvents;
import com.bytechef.ee.platform.user.scim.audit.ScimUserAuditMapper;
import com.bytechef.ee.platform.user.scim.exception.ScimBadRequestException;
import com.bytechef.ee.platform.user.scim.facade.ScimUserPatchOperations.Attribute;
import com.bytechef.ee.platform.user.scim.facade.ScimUserPatchOperations.AttributeChange;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser.Condition;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser.ScimFilter;
import com.bytechef.ee.platform.user.scim.model.ScimEmail;
import com.bytechef.ee.platform.user.scim.model.ScimName;
import com.bytechef.ee.platform.user.scim.model.ScimPatchRequest;
import com.bytechef.ee.platform.user.scim.model.ScimUser;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.service.ScimUserService;
import com.bytechef.ee.platform.user.util.SsoEmailPolicy;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.exception.IdentityProviderConflictException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.util.UserIdentifierUtils;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnScim
@Transactional
public class ScimUserFacade {

    private static final String EMAILS = "emails";
    private static final String EXTERNAL_ID = "externalId";
    private static final String FAMILY_NAME = "name.familyName";
    private static final String GIVEN_NAME = "name.givenName";
    private static final String USER_NAME = "userName";

    private final IdentityProviderService identityProviderService;
    private final ScimUserService scimUserService;
    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public ScimUserFacade(
        IdentityProviderService identityProviderService, ScimUserService scimUserService, TenantService tenantService,
        UserService userService) {

        this.identityProviderService = identityProviderService;
        this.scimUserService = scimUserService;
        this.tenantService = tenantService;
        this.userService = userService;
    }

    public static boolean isDeactivation(User user, ScimUser scimUser) {
        return user.isActivated() && Boolean.FALSE.equals(scimUser.active());
    }

    public static boolean isDeactivation(User user, ScimPatchRequest scimPatchRequest) {
        if (!user.isActivated()) {
            return false;
        }

        return isDeactivation(ScimUserPatchOperations.parse(scimPatchRequest));
    }

    public static void validate(ScimUser scimUser) {
        ScimValues.checkUserName(scimUser.userName());
        ScimValues.checkEmail(extractPrimaryEmail(scimUser));
        ScimValues.checkMaxLength(EXTERNAL_ID, scimUser.externalId(), ScimValues.EXTERNAL_ID_MAX_LENGTH);

        ScimName scimName = scimUser.name();

        if (scimName != null) {
            ScimValues.checkMaxLength(GIVEN_NAME, scimName.givenName(), ScimValues.NAME_MAX_LENGTH);
            ScimValues.checkMaxLength(FAMILY_NAME, scimName.familyName(), ScimValues.NAME_MAX_LENGTH);
        }
    }

    public static void validate(ScimPatchRequest scimPatchRequest) {
        ScimUserPatchOperations.parse(scimPatchRequest);
    }

    @Transactional(readOnly = true)
    public long countUsers(long identityProviderId) {
        return scimUserService.countUsers(identityProviderId);
    }

    @Audited(event = ScimUserAuditEvents.SCIM_USER_CREATED, mapper = ScimUserAuditMapper.class)
    public User createUser(long identityProviderId, ScimUser scimUser) {
        validate(scimUser);

        IdentityProvider identityProvider = identityProviderService.getIdentityProvider(identityProviderId);
        String userName = scimUser.userName();
        String email = ScimValues.checkEmail(extractPrimaryEmail(scimUser));

        checkDomain(identityProvider, USER_NAME, userName);
        checkDomain(identityProvider, EMAILS, email);
        checkNoOtherTenant(userName);
        checkNoOtherTenant(email);

        User account = scimUserService.fetchAccountByEmail(email)
            .orElseGet(() -> createAccount(userName, email));

        User user = userService.bindIdentityProvider(
            Objects.requireNonNull(account.getId()), identityProviderId, userName,
            !Boolean.FALSE.equals(scimUser.active()));

        user.setExternalId(scimUser.externalId());

        if (scimUser.name() != null) {
            applyName(user, scimUser.name());
        }

        userService.save(user);

        return user;
    }

    @Audited(event = ScimUserAuditEvents.SCIM_USER_DEACTIVATED, mapper = ScimUserAuditMapper.class)
    public Optional<User> deactivateUser(long identityProviderId, long id) {
        return scimUserService.fetchUser(identityProviderId, id)
            .flatMap(user -> userService.deactivate(id));
    }

    @Audited(event = ScimUserAuditEvents.SCIM_USER_DEACTIVATED, mapper = ScimUserAuditMapper.class)
    public Optional<User> deactivateUser(long identityProviderId, long id, ScimPatchRequest scimPatchRequest) {
        return applyPatch(identityProviderId, id, scimPatchRequest);
    }

    @Audited(event = ScimUserAuditEvents.SCIM_USER_DEACTIVATED, mapper = ScimUserAuditMapper.class)
    public Optional<User> deactivateUser(long identityProviderId, long id, ScimUser scimUser) {
        return applyReplace(identityProviderId, id, scimUser);
    }

    @Transactional(readOnly = true)
    public Optional<User> fetchUser(long identityProviderId, long id) {
        return scimUserService.fetchUser(identityProviderId, id);
    }

    @Transactional(readOnly = true)
    public Page<User> getUsers(long identityProviderId, Pageable pageable) {
        return scimUserService.getUsers(identityProviderId, pageable);
    }

    @Transactional(readOnly = true)
    public List<User> getUsers(long identityProviderId, ScimFilter scimFilter) {
        List<Condition> conditions = scimFilter.conditions();

        return getUsers(identityProviderId, conditions.getFirst())
            .stream()
            .filter(user -> conditions.stream()
                .allMatch(condition -> matches(user, condition)))
            .toList();
    }

    @Audited(event = ScimUserAuditEvents.SCIM_USER_PATCHED, mapper = ScimUserAuditMapper.class)
    public Optional<User> patchUser(long identityProviderId, long id, ScimPatchRequest scimPatchRequest) {
        return applyPatch(identityProviderId, id, scimPatchRequest);
    }

    @Audited(event = ScimUserAuditEvents.SCIM_USER_UPDATED, mapper = ScimUserAuditMapper.class)
    public Optional<User> replaceUser(long identityProviderId, long id, ScimUser scimUser) {
        return applyReplace(identityProviderId, id, scimUser);
    }

    private void applyAttributeChange(User user, AttributeChange attributeChange) {
        String value = attributeChange.value();

        switch (attributeChange.attribute()) {
            case ACTIVE -> user.setActivated(Boolean.parseBoolean(value));
            case EMAIL -> applyEmail(user, value);
            case EXTERNAL_ID -> user.setExternalId(value);
            case FAMILY_NAME -> user.setLastName(value);
            case GIVEN_NAME -> user.setFirstName(value);
            case USER_NAME -> applyUserName(user, value);
            default -> throw new IllegalStateException("Unexpected attribute: " + attributeChange.attribute());
        }
    }

    private void applyEmail(User user, String email) {
        if (!UserIdentifierUtils.isSame(email, user.getEmail())) {
            checkChangedValue(user, EMAILS, email);
            checkNoOtherUser(user, email);

            user.setEmail(email);
        }
    }

    private Optional<User> applyPatch(long identityProviderId, long id, ScimPatchRequest scimPatchRequest) {
        List<AttributeChange> attributeChanges = ScimUserPatchOperations.parse(scimPatchRequest);

        return fetchUser(identityProviderId, id, isDeactivation(attributeChanges))
            .map(user -> {
                for (AttributeChange attributeChange : attributeChanges) {
                    applyAttributeChange(user, attributeChange);
                }

                userService.save(user);

                return user;
            });
    }

    private Optional<User> applyReplace(long identityProviderId, long id, ScimUser scimUser) {
        validate(scimUser);

        return fetchUser(identityProviderId, id, Boolean.FALSE.equals(scimUser.active()))
            .map(user -> {
                applyUserName(user, scimUser.userName());
                applyEmail(user, ScimValues.checkEmail(extractPrimaryEmail(scimUser)));
                applyName(user, scimUser.name());

                user.setExternalId(scimUser.externalId());

                Boolean active = scimUser.active();

                if (active != null) {
                    user.setActivated(active);
                }

                if (user.getLangKey() == null) {
                    user.setLangKey(UserConstants.DEFAULT_LANGUAGE);
                }

                userService.save(user);

                return user;
            });
    }

    private void applyUserName(User user, String userName) {
        if (!UserIdentifierUtils.isSame(userName, user.getScimUserName())) {
            checkChangedValue(user, USER_NAME, userName);
        }

        user.setScimUserName(userName);
    }

    private static void applyName(User user, @Nullable ScimName scimName) {
        if (scimName == null) {
            user.setFirstName(null);
            user.setLastName(null);

            return;
        }

        user.setFirstName(scimName.givenName());
        user.setLastName(scimName.familyName());
    }

    private void checkChangedValue(User user, String attributeName, String value) {
        IdentityProvider identityProvider = identityProviderService.getIdentityProvider(user.getIdentityProviderId());

        checkDomain(identityProvider, attributeName, value);
        checkNoOtherTenant(value);
    }

    private static void checkDomain(IdentityProvider identityProvider, String attributeName, String value) {
        if (!SsoEmailPolicy.isAccepted(identityProvider, value)) {
            throw ScimBadRequestException.invalidValue(
                attributeName + " must be an email in one of the domains of the identity provider");
        }
    }

    private void checkNoOtherTenant(String value) {
        if (!tenantService.isMultiTenantEnabled()) {
            return;
        }

        String currentTenantId = TenantContext.getCurrentTenantId();

        boolean usedInOtherTenant = Stream.concat(
            tenantService.getTenantIdsByUserEmail(value)
                .stream(),
            tenantService.getTenantIdsByUserLogin(value)
                .stream())
            .anyMatch(tenantId -> !tenantId.equals(currentTenantId));

        if (usedInOtherTenant) {
            throw new IdentityProviderConflictException();
        }
    }

    private void checkNoOtherUser(User user, String email) {
        List<User> similarEmailUsers = userService.getUsersBySimilarEmail(email);

        boolean usedByOtherUser = similarEmailUsers.stream()
            .anyMatch(similarEmailUser -> !Objects.equals(similarEmailUser.getId(), user.getId()));

        if (usedByOtherUser) {
            throw new EmailAlreadyUsedException();
        }
    }

    private User createAccount(String userName, String email) {
        String login = userName.toLowerCase(Locale.ROOT);

        ScimValues.checkMaxLength(USER_NAME, login, UserConstants.LOGIN_MAX_LENGTH);

        AdminUserDTO adminUserDTO = new AdminUserDTO();

        adminUserDTO.setAuthorities(Set.of(AuthorityConstants.USER));
        adminUserDTO.setEmail(email);
        adminUserDTO.setLogin(login);

        return userService.create(adminUserDTO);
    }

    private Optional<User> fetchUser(long identityProviderId, long id, boolean deactivation) {
        Optional<User> userOptional = scimUserService.fetchUser(identityProviderId, id);

        return deactivation ? userOptional.flatMap(user -> userService.deactivate(id)) : userOptional;
    }

    private List<User> getUsers(long identityProviderId, Condition condition) {
        String value = condition.value();

        return switch (condition.attribute()) {
            case EMAIL -> scimUserService.fetchUserByEmail(identityProviderId, value)
                .stream()
                .toList();
            case EXTERNAL_ID -> scimUserService.getUsersByExternalId(identityProviderId, value);
            case USER_NAME -> scimUserService.fetchUserByScimUserName(identityProviderId, value)
                .stream()
                .toList();
        };
    }

    private static boolean isDeactivation(List<AttributeChange> attributeChanges) {
        String active = null;

        for (AttributeChange attributeChange : attributeChanges) {
            if (attributeChange.attribute() == Attribute.ACTIVE) {
                active = attributeChange.value();
            }
        }

        return "false".equals(active);
    }

    private static boolean matches(User user, Condition condition) {
        String value = condition.value();

        return switch (condition.attribute()) {
            case EMAIL -> UserIdentifierUtils.isSame(value, user.getEmail());
            case EXTERNAL_ID -> value.equals(user.getExternalId());
            case USER_NAME -> UserIdentifierUtils.isSame(value, user.getScimUserName());
        };
    }

    private static String extractPrimaryEmail(ScimUser scimUser) {
        List<ScimEmail> scimEmails = scimUser.emails();

        if (scimEmails == null) {
            return scimUser.userName();
        }

        return scimEmails.stream()
            .filter(scimEmail -> StringUtils.isNotBlank(scimEmail.value()))
            .min(Comparator.comparing(scimEmail -> !scimEmail.primary()))
            .map(ScimEmail::value)
            .orElse(scimUser.userName());
    }
}
