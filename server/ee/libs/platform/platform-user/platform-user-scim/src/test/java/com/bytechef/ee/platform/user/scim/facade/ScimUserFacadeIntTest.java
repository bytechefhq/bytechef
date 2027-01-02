/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.scim.config.ScimIntTestConfiguration;
import com.bytechef.ee.platform.user.scim.exception.ScimBadRequestException;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser.Attribute;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser.Condition;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser.ScimFilter;
import com.bytechef.ee.platform.user.scim.model.ScimEmail;
import com.bytechef.ee.platform.user.scim.model.ScimName;
import com.bytechef.ee.platform.user.scim.model.ScimPatchOperation;
import com.bytechef.ee.platform.user.scim.model.ScimPatchRequest;
import com.bytechef.ee.platform.user.scim.model.ScimUser;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.service.ScimUserService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.exception.IdentityProviderConflictException;
import com.bytechef.platform.user.exception.LastActiveAdminException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ScimIntTestConfiguration.class,
    properties = {
        "bytechef.security.sso.enabled=true", "bytechef.tenant.mode=multi"
    })
@Transactional
class ScimUserFacadeIntTest {

    private static final long MISSING_USER_ID = Long.MAX_VALUE;

    @Autowired
    private CacheManager cacheManager;

    private long identityProviderId;

    @Autowired
    private IdentityProviderService identityProviderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private ScimUserFacade scimUserFacade;

    @Autowired
    private ScimUserService scimUserService;

    @Autowired
    private TenantService tenantService;

    @Autowired
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        for (String cacheName : cacheManager.getCacheNames()) {
            Objects.requireNonNull(cacheManager.getCache(cacheName))
                .clear();
        }

        identityProviderId = createIdentityProvider("Okta", "example.com");

        reset(tenantService);
    }

    @Test
    void testIsDeactivationForScimUser() {
        assertThat(ScimUserFacade.isDeactivation(createUser(true), createScimUser("john.doe@example.com", false)))
            .isTrue();
        assertThat(ScimUserFacade.isDeactivation(createUser(true), createScimUser("john.doe@example.com", true)))
            .isFalse();
        assertThat(ScimUserFacade.isDeactivation(createUser(false), createScimUser("john.doe@example.com", false)))
            .isFalse();
        assertThat(ScimUserFacade.isDeactivation(createUser(false), createScimUser("john.doe@example.com", true)))
            .isFalse();
    }

    @Test
    void testIsDeactivationForPatchRecognizesEveryFormOfActiveFalse() {
        List<ScimPatchRequest> scimPatchRequests = List.of(
            createPatchRequest(new ScimPatchOperation("replace", "active", "false")),
            createPatchRequest(new ScimPatchOperation("Replace", "active", Boolean.FALSE)),
            createPatchRequest(new ScimPatchOperation("replace", null, Map.of("active", false))),
            createPatchRequest(new ScimPatchOperation("Add", "active", "false")),
            createPatchRequest(new ScimPatchOperation("add", null, Map.of("active", false))));

        for (ScimPatchRequest scimPatchRequest : scimPatchRequests) {
            assertThat(ScimUserFacade.isDeactivation(createUser(true), scimPatchRequest)).isTrue();
            assertThat(ScimUserFacade.isDeactivation(createUser(false), scimPatchRequest)).isFalse();
        }
    }

    @Test
    void testIsDeactivationForPatchUsesTheLastActiveOperation() {
        ScimPatchRequest deactivateThenActivate = createPatchRequest(
            new ScimPatchOperation("replace", "active", "false"), new ScimPatchOperation("replace", "active", "true"));
        ScimPatchRequest activateThenDeactivate = createPatchRequest(
            new ScimPatchOperation("replace", "active", "true"), new ScimPatchOperation("replace", "active", "false"));
        ScimPatchRequest withoutActive = createPatchRequest(
            new ScimPatchOperation("replace", "name.givenName", "John"),
            new ScimPatchOperation("replace", null, Map.of("displayName", "John Doe")));

        assertThat(ScimUserFacade.isDeactivation(createUser(true), deactivateThenActivate)).isFalse();
        assertThat(ScimUserFacade.isDeactivation(createUser(true), activateThenDeactivate)).isTrue();
        assertThat(ScimUserFacade.isDeactivation(createUser(true), withoutActive)).isFalse();
    }

    @Test
    void testIsDeactivationForPatchRejectsRemoveOfActive() {
        ScimPatchRequest scimPatchRequest = createPatchRequest(new ScimPatchOperation("remove", "active", null));

        assertScimBadRequest(
            () -> ScimUserFacade.isDeactivation(createUser(true), scimPatchRequest),
            ScimBadRequestException.MUTABILITY);
    }

    @Test
    void testCreateUserStoresTheScimAttributes() {
        ScimUser scimUser = new ScimUser(
            List.of(ScimUser.SCHEMA), null, "ext-1", "John.Doe@Example.com", new ScimName("John Doe", "Doe", "John"),
            "John Doe",
            List.of(
                new ScimEmail("john.home@example.com", "home", false),
                new ScimEmail("john.work@example.com", "work", true)),
            true, null, null);

        User createdUser = scimUserFacade.createUser(identityProviderId, scimUser);

        User storedUser = fetchStoredUser(createdUser.getId());

        assertThat(storedUser.getLogin()).isEqualTo("john.doe@example.com");
        assertThat(storedUser.getScimUserName()).isEqualTo("John.Doe@Example.com");
        assertThat(storedUser.getIdentityProviderId()).isEqualTo(identityProviderId);
        assertThat(findAuthorityNames(storedUser.getId())).containsExactly(AuthorityConstants.USER);
        assertThat(storedUser.getEmail()).isEqualTo("john.work@example.com");
        assertThat(storedUser.getFirstName()).isEqualTo("John");
        assertThat(storedUser.getLastName()).isEqualTo("Doe");
        assertThat(storedUser.getExternalId()).isEqualTo("ext-1");
        assertThat(storedUser.getLangKey()).isEqualTo(UserConstants.DEFAULT_LANGUAGE);
        assertThat(storedUser.isActivated()).isTrue();
    }

    @Test
    void testCreateUserStoresTheExternalIdSoItCanBeFilteredByExactly() {
        User createdUser =
            scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", "00u-john", true));

        scimUserFacade.createUser(identityProviderId, createScimUser("jane.doe@example.com", "00u-jane", true));

        assertThat(scimUserService.getUsersByExternalId(identityProviderId, "00u-john"))
            .extracting(User::getId)
            .containsExactly(createdUser.getId());
        assertThat(scimUserService.getUsersByExternalId(identityProviderId, "00U-JOHN")).isEmpty();
    }

    @Test
    void testCreateUserStoresTheUserNameLowercasedSoTheLowercasedLoginFindsIt() {
        User createdUser = scimUserFacade.createUser(identityProviderId,
            new ScimUser(null, null, null, "John.Doe@Example.com", null, null, null, true, null, null));

        assertThat(userService.fetchUserByLogin("john.doe@example.com"))
            .map(User::getId)
            .contains(createdUser.getId());
    }

    @Test
    void testCreateUserWithActiveFalseStoresADisabledUserThatIsStillListed() {
        long userCount = userService.countUsers();

        User createdUser = scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", false));

        User storedUser = fetchStoredUser(createdUser.getId());

        assertThat(storedUser.isActivated()).isFalse();
        assertThat(storedUser.getActivationKey()).isNull();

        Page<User> userPage = userService.getAllManagedUsers(PageRequest.of(0, 100));

        assertThat(userPage.getContent())
            .extracting(User::getId)
            .contains(createdUser.getId());
        assertThat(userService.countUsers()).isEqualTo(userCount + 1);
    }

    @Test
    void testSocialSignInRefusesAUserCreatedInactive() {
        scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", false));

        assertSocialSignInIsRefused("john.doe@example.com");
    }

    @Test
    void testSocialSignInRefusesAUserDeactivatedByAPatch() {
        User createdUser = scimUserFacade.createUser(
            identityProviderId, createScimUser("john.doe@example.com", true));

        scimUserFacade.deactivateUser(
            identityProviderId, createdUser.getId(),
            createPatchRequest(new ScimPatchOperation("replace", "active", false)));

        assertSocialSignInIsRefused("john.doe@example.com");
    }

    @Test
    void testSocialSignInRefusesAnInvitedUserProvisionedInactive() {
        saveInvitedUser("john.doe@example.com", "john.doe@example.com");

        scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", false));

        assertSocialSignInIsRefused("john.doe@example.com");
    }

    @Test
    void testSocialSignInFindsAnInvitedUserProvisionedActive() {
        User invitedUser = saveInvitedUser("john.doe@example.com", "john.doe@example.com");

        scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", true));

        User signedInUser = signIn("john.doe@example.com");

        assertThat(signedInUser.getId()).isEqualTo(invitedUser.getId());
    }

    @Test
    void testCreateUserWithActiveTrueStoresAnActivatedUser() {
        User createdUser = scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", true));

        assertThat(fetchStoredUser(createdUser.getId()).isActivated()).isTrue();
    }

    @Test
    void testCreateUserUsesTheFirstEmailWhenNoneIsPrimary() {
        ScimUser scimUser = new ScimUser(
            null, null, null, "john.doe@example.com", null, null,
            List.of(new ScimEmail("first@example.com", "work", false),
                new ScimEmail("second@example.com", "home", false)),
            true, null, null);

        User createdUser = scimUserFacade.createUser(identityProviderId, scimUser);

        assertThat(fetchStoredUser(createdUser.getId()).getEmail()).isEqualTo("first@example.com");
    }

    @Test
    void testCreateUserFallsBackToTheUserNameWhenEmailsAreMissing() {
        User firstUser = scimUserFacade.createUser(identityProviderId,
            new ScimUser(null, null, null, "john@example.com", null, null, null, true, null, null));
        User secondUser = scimUserFacade.createUser(identityProviderId,
            new ScimUser(null, null, null, "jane@example.com", null, null, List.of(), true, null, null));

        assertThat(fetchStoredUser(firstUser.getId()).getEmail()).isEqualTo("john@example.com");
        assertThat(fetchStoredUser(secondUser.getId()).getEmail()).isEqualTo("jane@example.com");
    }

    @Test
    void testCreateUserWithoutNameLeavesTheNamesUnset() {
        User createdUser = scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", true));

        User storedUser = fetchStoredUser(createdUser.getId());

        assertThat(storedUser.getFirstName()).isNull();
        assertThat(storedUser.getLastName()).isNull();
    }

    @Test
    void testCreateUserStoresAnExternalIdOf255CharactersCountedInCodePoints() {
        String externalId = "😀".repeat(255);

        User createdUser =
            scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", externalId, true));

        assertThat(fetchStoredUser(createdUser.getId()).getExternalId()).isEqualTo(externalId);
    }

    @ParameterizedTest
    @MethodSource("unstorableScimUsers")
    void testCreateUserRejectsValuesTheColumnsCannotStoreWithInvalidValue(ScimUser scimUser) {
        long userCount = userService.countUsers();

        assertScimBadRequest(() -> scimUserFacade.createUser(identityProviderId, scimUser),
            ScimBadRequestException.INVALID_VALUE);

        assertThat(userService.countUsers()).isEqualTo(userCount);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "s\u0131ster@example.com", "\u017Fister@example.com"
    })
    void testCreateUserNeverBindsAnAccountWithALookAlikeEmail(String email) {
        User account = createUnboundUser("sister", "sister@example.com");

        long userCount = userService.countUsers();

        assertThatThrownBy(
            () -> scimUserFacade.createUser(identityProviderId, createScimUserWithEmail("new@example.com", email)))
                .isInstanceOf(EmailAlreadyUsedException.class);

        User storedUser = fetchStoredUser(account.getId());

        assertThat(storedUser.getIdentityProviderId()).isNull();
        assertThat(userService.countUsers()).isEqualTo(userCount);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "sister@example.com", "s\u0131ster@example.com", "\u017Fister@example.com"
    })
    void testReplaceAndPatchUserRefuseAnEmailThatMatchesOrLooksLikeAnotherUsersEmail(String email) {
        createUnboundUser("sister", "sister@example.com");

        User otherUser = createStoredUser("john.doe@example.com", "john.doe@example.com");

        assertThatThrownBy(
            () -> scimUserFacade.replaceUser(
                identityProviderId, otherUser.getId(), createScimUserWithEmail("john.doe@example.com", email)))
                    .isInstanceOf(EmailAlreadyUsedException.class);
        assertThatThrownBy(
            () -> scimUserFacade.patchUser(
                identityProviderId, otherUser.getId(),
                createPatchRequest(new ScimPatchOperation("replace", "emails[type eq \"work\"].value", email))))
                    .isInstanceOf(EmailAlreadyUsedException.class);

        User storedUser = fetchStoredUser(otherUser.getId());

        assertThat(storedUser.getEmail()).isEqualTo("john.doe@example.com");
    }

    @Test
    void testAnEmailOrUserNameThatLowercasingChangesIntoAnotherOneIsRejected() {
        createUnboundUser("kelvin", "kelvin@example.com");

        String email = "\u212Aelvin@example.com";

        assertScimBadRequest(
            () -> scimUserFacade.createUser(identityProviderId, createScimUserWithEmail("new@example.com", email)),
            "invalidValue");
        assertScimBadRequest(
            () -> scimUserFacade.createUser(identityProviderId, createScimUserWithEmail(email, "new@example.com")),
            "invalidValue");
    }

    @Test
    void testGetUsersIgnoresALookAlikeValue() {
        createStoredUser("kelvin@example.com", "sister@example.com");

        assertThat(getUserIds(Attribute.USER_NAME, "\u212Aelvin@example.com")).isEmpty();
        assertThat(getUserIds(Attribute.EMAIL, "s\u0131ster@example.com")).isEmpty();
        assertThat(getUserIds(Attribute.USER_NAME, "KELVIN@example.com")).hasSize(1);
        assertThat(getUserIds(Attribute.EMAIL, "SISTER@example.com")).hasSize(1);
    }

    @Test
    void testReplaceUserStoresTheScimAttributes() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        ScimUser scimUser = new ScimUser(
            null, null, "ext-2", "New.Login@Example.com", new ScimName(null, "Smith", "Jane"), null,
            List.of(new ScimEmail("jane@example.com", "work", true)), true, null, null);

        Optional<User> replacedUser = scimUserFacade.replaceUser(identityProviderId, existingUser.getId(), scimUser);

        assertThat(replacedUser)
            .map(User::getId)
            .contains(existingUser.getId());

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getLogin()).isEqualTo("john.doe@example.com");
        assertThat(storedUser.getScimUserName()).isEqualTo("New.Login@Example.com");
        assertThat(storedUser.getEmail()).isEqualTo("jane@example.com");
        assertThat(storedUser.getFirstName()).isEqualTo("Jane");
        assertThat(storedUser.getLastName()).isEqualTo("Smith");
        assertThat(storedUser.getExternalId()).isEqualTo("ext-2");
        assertThat(storedUser.isActivated()).isTrue();
    }

    @Test
    void testReplaceUserKeepsTheLangKeyAndImageUrlTheScimResourceDoesNotManage() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.replaceUser(identityProviderId, existingUser.getId(),
            createScimUser("john.doe@example.com", true));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getImageUrl()).isEqualTo("https://example.com/john.png");
        assertThat(storedUser.getLangKey()).isEqualTo("de");
    }

    @Test
    void testReplaceUserDefaultsAMissingLangKey() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        existingUser.setLangKey(null);

        userService.save(existingUser);

        scimUserFacade.replaceUser(identityProviderId, existingUser.getId(),
            createScimUser("john.doe@example.com", true));

        assertThat(fetchStoredUser(existingUser.getId()).getLangKey()).isEqualTo(UserConstants.DEFAULT_LANGUAGE);
    }

    @Test
    void testReplaceUserReturnsEmptyWhenTheUserDoesNotExist() {
        long userCount = userService.countUsers();

        assertThat(scimUserFacade.replaceUser(identityProviderId, MISSING_USER_ID,
            createScimUser("john.doe@example.com", true))).isEmpty();
        assertThat(scimUserFacade.deactivateUser(identityProviderId, MISSING_USER_ID,
            createScimUser("john.doe@example.com", false))).isEmpty();
        assertThat(userService.countUsers()).isEqualTo(userCount);
    }

    @Test
    void testReplaceUserRejectsAnExternalIdLongerThan255CharactersAndKeepsTheStoredUser() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        ScimUser scimUser = createScimUser("jane.doe@example.com", "x".repeat(256), true);

        assertScimBadRequest(
            () -> scimUserFacade.replaceUser(identityProviderId, existingUser.getId(), scimUser),
            ScimBadRequestException.INVALID_VALUE);
        assertScimBadRequest(
            () -> scimUserFacade.deactivateUser(identityProviderId, existingUser.getId(), scimUser),
            ScimBadRequestException.INVALID_VALUE);

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getScimUserName()).isEqualTo("john.doe@example.com");
        assertThat(storedUser.getExternalId()).isNull();
    }

    @Test
    void testDeactivateUserWithScimUserDisablesTheUserAndKeepsTheLangKeyAndImageUrl() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        Optional<User> deactivatedUser = scimUserFacade.deactivateUser(identityProviderId,
            existingUser.getId(), createScimUser("john.doe@example.com", false));

        assertThat(deactivatedUser)
            .map(User::isActivated)
            .contains(false);

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.isActivated()).isFalse();
        assertThat(storedUser.getImageUrl()).isEqualTo("https://example.com/john.png");
        assertThat(storedUser.getLangKey()).isEqualTo("de");
    }

    @Test
    void testPatchUserAppliesReplaceOperationsCaseInsensitively() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        Optional<User> patchedUser = scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation("replace", "userName", "jane.smith@example.com"),
                new ScimPatchOperation("Replace", "name.givenName", "Jane"),
                new ScimPatchOperation("REPLACE", "name.familyName", "Smith")));

        assertThat(patchedUser).isPresent();

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getScimUserName()).isEqualTo("jane.smith@example.com");
        assertThat(storedUser.getFirstName()).isEqualTo("Jane");
        assertThat(storedUser.getLastName()).isEqualTo("Smith");
        assertThat(storedUser.getEmail()).isEqualTo("john@example.com");
        assertThat(storedUser.isActivated()).isTrue();
    }

    @Test
    void testPatchUserReplaceOfTheWholeNameClearsTheOmittedNameParts() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(new ScimPatchOperation("replace", "name", Map.of("givenName", "Jane"))));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getFirstName()).isEqualTo("Jane");
        assertThat(storedUser.getLastName()).isNull();
    }

    @Test
    void testPatchUserPathlessReplaceOfTheWholeNameClearsTheOmittedNameParts() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation("replace", null, Map.of("name", Map.of("familyName", "Smith")))));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getFirstName()).isNull();
        assertThat(storedUser.getLastName()).isEqualTo("Smith");
    }

    @Test
    void testPatchUserAddOfTheWholeNameKeepsTheOmittedNameParts() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(new ScimPatchOperation("add", "name", Map.of("givenName", "Jane"))));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getFirstName()).isEqualTo("Jane");
        assertThat(storedUser.getLastName()).isEqualTo("Doe");
    }

    @Test
    void testPatchUserReplacesTheExternalIdSoTheNewValueCanBeFilteredBy() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(), createPatchRequest(new ScimPatchOperation("replace", "externalId", "old-id")));
        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(), createPatchRequest(new ScimPatchOperation("replace", "externalId", "new-id")));

        assertThat(scimUserService.getUsersByExternalId(identityProviderId, "old-id")).isEmpty();
        assertThat(scimUserService.getUsersByExternalId(identityProviderId, "new-id"))
            .extracting(User::getId)
            .containsExactly(existingUser.getId());
        assertThat(fetchStoredUser(existingUser.getId()).getEmail()).isEqualTo("john@example.com");
    }

    @Test
    void testPatchUserAppliesEveryAttributeOfAPathlessReplaceValue() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation(
                    "replace", null, Map.of("externalId", "new-external-id", "name.familyName", "Smith"))));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getExternalId()).isEqualTo("new-external-id");
        assertThat(storedUser.getLastName()).isEqualTo("Smith");
        assertThat(storedUser.isActivated()).isTrue();
    }

    @Test
    void testAUserNameIsReturnedAsSentAndFoundInAnyCase() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(
            identityProviderId, existingUser.getId(),
            createPatchRequest(new ScimPatchOperation("replace", "userName", "Jane.Smith@Example.com")));

        assertThat(getUserIds(Attribute.USER_NAME, "jane.SMITH@example.com")).containsExactly(existingUser.getId());
        assertThat(getUserIds(Attribute.USER_NAME, "john.doe@example.com")).isEmpty();

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getScimUserName()).isEqualTo("Jane.Smith@Example.com");
        assertThat(storedUser.getLogin()).isEqualTo("john.doe@example.com");
    }

    @Test
    void testPatchUserIgnoresAttributesTheUserResourceDoesNotMap() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(new ScimPatchOperation("replace", "externalId", "ext-1")));

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation("replace", "displayName", "Ignored"),
                new ScimPatchOperation("add", "title", "Ignored"),
                new ScimPatchOperation("Add", "emails[type eq \"home\"].value", "ignored@example.com"),
                new ScimPatchOperation("remove", "phoneNumbers", null),
                new ScimPatchOperation("replace", null, Map.of("displayName", "Ignored")),
                new ScimPatchOperation("add", null, Map.of("preferredLanguage", "fr"))));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getScimUserName()).isEqualTo("john.doe@example.com");
        assertThat(storedUser.getEmail()).isEqualTo("john@example.com");
        assertThat(storedUser.getExternalId()).isEqualTo("ext-1");
        assertThat(storedUser.getFirstName()).isEqualTo("John");
        assertThat(storedUser.getLastName()).isEqualTo("Doe");
        assertThat(storedUser.getLangKey()).isEqualTo("de");
        assertThat(storedUser.isActivated()).isTrue();
    }

    @Test
    void testPatchUserAppliesAddOperationsWithAPathCaseInsensitively() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation("Add", "externalId", "new-external-id"),
                new ScimPatchOperation("add", "userName", "Jane.Smith@Example.com"),
                new ScimPatchOperation("ADD", "name.givenName", "Jane"),
                new ScimPatchOperation("Add", "name.familyName", "Smith")));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getExternalId()).isEqualTo("new-external-id");
        assertThat(storedUser.getScimUserName()).isEqualTo("Jane.Smith@Example.com");
        assertThat(storedUser.getFirstName()).isEqualTo("Jane");
        assertThat(storedUser.getLastName()).isEqualTo("Smith");
        assertThat(storedUser.isActivated()).isTrue();
    }

    @Test
    void testPatchUserAppliesEveryAttributeOfAPathlessAddValue() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        Map<String, Object> value = new LinkedHashMap<>();

        value.put("externalId", "new-external-id");
        value.put("name.familyName", "Smith");
        value.put("name", Map.of("givenName", "Jane"));
        value.put("active", "False");

        scimUserFacade.patchUser(identityProviderId, existingUser.getId(),
            createPatchRequest(new ScimPatchOperation("Add", null, value)));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getExternalId()).isEqualTo("new-external-id");
        assertThat(storedUser.getFirstName()).isEqualTo("Jane");
        assertThat(storedUser.getLastName()).isEqualTo("Smith");
        assertThat(storedUser.isActivated()).isFalse();
    }

    @Test
    void testPatchUserAcceptsCaseInsensitiveAndSchemaQualifiedPaths() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation("replace", "urn:ietf:params:scim:schemas:core:2.0:User:externalId", "ext-9"),
                new ScimPatchOperation("replace", "NAME.GIVENNAME", "Jane"),
                new ScimPatchOperation("add", "name", Map.of("familyName", "Smith"))));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getExternalId()).isEqualTo("ext-9");
        assertThat(storedUser.getFirstName()).isEqualTo("Jane");
        assertThat(storedUser.getLastName()).isEqualTo("Smith");
    }

    @Test
    void testPatchUserRemoveUnassignsOptionalAttributes() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(), createPatchRequest(new ScimPatchOperation("replace", "externalId", "ext-1")));

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation("Remove", "externalId", null),
                new ScimPatchOperation("remove", "name.givenName", null)));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getExternalId()).isNull();
        assertThat(storedUser.getFirstName()).isNull();
        assertThat(storedUser.getLastName()).isEqualTo("Doe");
        assertThat(storedUser.getScimUserName()).isEqualTo("john.doe@example.com");
        assertThat(storedUser.isActivated()).isTrue();
        assertThat(scimUserService.getUsersByExternalId(identityProviderId, "ext-1")).isEmpty();
    }

    @Test
    void testPatchUserRemoveOfNameUnassignsTheGivenAndFamilyName() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(identityProviderId, existingUser.getId(),
            createPatchRequest(new ScimPatchOperation("remove", "name", null)));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getFirstName()).isNull();
        assertThat(storedUser.getLastName()).isNull();
    }

    @Test
    void testPatchUserStoresAnExternalIdOf255Characters() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        String externalId = "x".repeat(255);

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(), createPatchRequest(new ScimPatchOperation("add", "externalId", externalId)));

        assertThat(fetchStoredUser(existingUser.getId()).getExternalId()).isEqualTo(externalId);
    }

    @Test
    void testPatchUserRejectsRemoveOfUserNameOrActiveWithMutability() {
        assertPatchRejected(ScimBadRequestException.MUTABILITY, new ScimPatchOperation("remove", "userName", null));
        assertPatchRejected(ScimBadRequestException.MUTABILITY, new ScimPatchOperation("Remove", "active", null));
    }

    @Test
    void testPatchUserRejectsRemoveWithoutPathWithNoTarget() {
        assertPatchRejected(
            ScimBadRequestException.NO_TARGET, new ScimPatchOperation("remove", null, Map.of("externalId", "x")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "move", "copy", "test", ""
    })
    void testPatchUserRejectsUnknownOperationsWithInvalidSyntax(String operation) {
        assertPatchRejected(
            ScimBadRequestException.INVALID_SYNTAX, new ScimPatchOperation(operation, "externalId", "x"));
    }

    @Test
    void testPatchUserRejectsMalformedRequestsWithInvalidSyntax() {
        assertPatchRejected(ScimBadRequestException.INVALID_SYNTAX, new ScimPatchOperation(null, "externalId", "x"));
        assertPatchRejected(ScimBadRequestException.INVALID_SYNTAX, new ScimPatchOperation("add", null, "x"));
        assertPatchRejected(ScimBadRequestException.INVALID_SYNTAX);

        User existingUser = createStoredUser("jane.doe@example.com", "jane@example.com");

        assertScimBadRequest(
            () -> scimUserFacade.patchUser(identityProviderId, existingUser.getId(), new ScimPatchRequest(null, null)),
            ScimBadRequestException.INVALID_SYNTAX);
    }

    @Test
    void testPatchUserRejectsAnExternalIdLongerThan255CharactersWithInvalidValue() {
        String externalId = "x".repeat(256);

        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("Add", "externalId", externalId));
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("replace", "externalId", externalId));
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE,
            new ScimPatchOperation("add", null, Map.of("externalId", externalId)));
    }

    @Test
    void testPatchUserRejectsValuesLongerThanTheirColumnsWithInvalidValue() {
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE,
            new ScimPatchOperation("add", "userName", "u".repeat(244) + "@example.com"));
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("add", "name.givenName", "g".repeat(51)));
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE,
            new ScimPatchOperation("replace", "name.familyName", "f".repeat(51)));
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE,
            new ScimPatchOperation("replace", "name", Map.of("givenName", "g".repeat(51))));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "@example.com", "john doe@example.com", "john@@example.com"
    })
    void testPatchUserRejectsAUserNameThatIsNotAnEmailWithInvalidValue(String userName) {
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("replace", "userName", userName));
    }

    @Test
    void testPatchUserRejectsAMissingUserNameAndANonBooleanActiveWithInvalidValue() {
        assertPatchRejected(ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("replace", "userName", " "));
        assertPatchRejected(ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("add", "userName", null));
        assertPatchRejected(ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("replace", "active", "yes"));
        assertPatchRejected(ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("add", "active", null));
    }

    @Test
    void testPatchUserRejectsMultipleValuesForASingleValuedAttributeWithInvalidValue() {
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("add", "externalId", List.of("a", "b")));
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("add", "externalId", Map.of("a", "b")));
    }

    @Test
    void testPatchUserValidatesEveryOperationBeforeApplyingAny() {
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE,
            new ScimPatchOperation("replace", "name.givenName", "Jane"),
            new ScimPatchOperation("add", "externalId", "x".repeat(256)));
    }

    @Test
    void testPatchUserReturnsEmptyWhenTheUserDoesNotExist() {
        long userCount = userService.countUsers();

        assertThat(
            scimUserFacade.patchUser(identityProviderId,
                MISSING_USER_ID, createPatchRequest(new ScimPatchOperation("replace", "userName", "x@example.com"))))
                    .isEmpty();
        assertThat(userService.countUsers()).isEqualTo(userCount);
    }

    @Test
    void testDeactivateUserWithPatchDisablesTheStoredUser() {
        User firstUser = createStoredUser("john.doe@example.com", "john@example.com");
        User secondUser = createStoredUser("jane.doe@example.com", "jane@example.com");

        scimUserFacade.deactivateUser(identityProviderId,
            firstUser.getId(), createPatchRequest(new ScimPatchOperation("replace", "active", "False")));
        scimUserFacade.deactivateUser(identityProviderId,
            secondUser.getId(), createPatchRequest(new ScimPatchOperation("replace", null, Map.of("active", false))));

        assertThat(fetchStoredUser(firstUser.getId()).isActivated()).isFalse();
        assertThat(fetchStoredUser(secondUser.getId()).isActivated()).isFalse();
    }

    @Test
    void testPatchUserReactivatesADisabledUser() {
        User createdUser = scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", false));

        scimUserFacade.patchUser(identityProviderId,
            createdUser.getId(), createPatchRequest(new ScimPatchOperation("replace", "active", true)));

        assertThat(fetchStoredUser(createdUser.getId()).isActivated()).isTrue();
    }

    @Test
    void testDeactivateUserKeepsTheUserAndItsIdentityProvider() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        List<String> authorityNames = findAuthorityNames(existingUser.getId());

        assertThat(scimUserFacade.deactivateUser(identityProviderId, existingUser.getId()))
            .map(User::isActivated)
            .contains(false);

        User deactivatedUser = fetchStoredUser(existingUser.getId());

        assertThat(deactivatedUser.isActivated()).isFalse();
        assertThat(deactivatedUser.getIdentityProviderId()).isEqualTo(identityProviderId);

        scimUserFacade.patchUser(
            identityProviderId, existingUser.getId(),
            createPatchRequest(new ScimPatchOperation("replace", "active", true)));

        User reactivatedUser = fetchStoredUser(existingUser.getId());

        assertThat(reactivatedUser.isActivated()).isTrue();
        assertThat(reactivatedUser.getIdentityProviderId()).isEqualTo(identityProviderId);
        assertThat(findAuthorityNames(existingUser.getId())).isEqualTo(authorityNames);
    }

    @Test
    void testAUserOfAnotherIdentityProviderOrOfNoneIsNotFound() {
        long otherIdentityProviderId = createIdentityProvider("Entra", "example.org");

        User boundUser = createStoredUser("john.doe@example.com", "john@example.com");
        User unboundUser = createUnboundUser("jane", "jane@example.com");

        ScimPatchRequest scimPatchRequest = createPatchRequest(new ScimPatchOperation("replace", "active", false));

        assertNotFound(otherIdentityProviderId, boundUser.getId(), scimPatchRequest);
        assertNotFound(identityProviderId, unboundUser.getId(), scimPatchRequest);

        assertThat(scimUserFacade.countUsers(otherIdentityProviderId)).isZero();
        assertThat(scimUserFacade.countUsers(identityProviderId)).isOne();
        assertThat(scimUserFacade.getUsers(otherIdentityProviderId, PageRequest.of(0, 100))).isEmpty();
        assertThat(scimUserFacade.getUsers(identityProviderId, PageRequest.of(0, 100)))
            .extracting(User::getId)
            .containsExactly(boundUser.getId());
        assertThat(
            scimUserFacade.getUsers(
                otherIdentityProviderId, createFilter(new Condition(Attribute.EMAIL, "john@example.com")))).isEmpty();
        assertThat(getUserIds(Attribute.EMAIL, "jane@example.com")).isEmpty();
        assertThat(getUserIds(Attribute.USER_NAME, "jane")).isEmpty();
    }

    @Test
    void testGetUsersWithSeveralConditions() {
        User firstUser = createStoredUser("john.doe@example.com", "john@example.com");
        User secondUser = createStoredUser("jane.doe@example.com", "jane@example.com");

        for (User user : List.of(firstUser, secondUser)) {
            scimUserFacade.patchUser(
                identityProviderId, user.getId(),
                createPatchRequest(new ScimPatchOperation("replace", "externalId", "Shared")));
        }

        assertThat(getUserIds(Attribute.EXTERNAL_ID, "Shared"))
            .containsExactlyInAnyOrder(firstUser.getId(), secondUser.getId());
        assertThat(getUserIds(Attribute.EXTERNAL_ID, "shared")).isEmpty();
        assertThat(getUserIds(Attribute.EMAIL, "JOHN@example.com")).containsExactly(firstUser.getId());
        assertThat(
            scimUserFacade.getUsers(
                identityProviderId,
                createFilter(
                    new Condition(Attribute.EXTERNAL_ID, "Shared"),
                    new Condition(Attribute.USER_NAME, "JANE.doe@example.com"),
                    new Condition(Attribute.EMAIL, "jane@example.com"))))
                        .extracting(User::getId)
                        .containsExactly(secondUser.getId());
        assertThat(
            scimUserFacade.getUsers(
                identityProviderId,
                createFilter(
                    new Condition(Attribute.USER_NAME, "john.doe@example.com"),
                    new Condition(Attribute.EMAIL, "jane@example.com")))).isEmpty();
    }

    @Test
    void testCreateUserBindsAnExistingAccountAndKeepsItsLoginPasswordAndAuthorities() {
        User account = createUnboundUser("jane", "jane@example.com");

        assignAuthority(account.getId(), AuthorityConstants.ADMIN);

        String passwordHash = findPasswordHash(account.getId());

        User createdUser = scimUserFacade.createUser(
            identityProviderId,
            new ScimUser(
                null, null, "ext-1", "Jane.Doe@Example.com", null, null,
                List.of(new ScimEmail("Jane@Example.com", "work", true)), true, null, null));

        assertThat(createdUser.getId()).isEqualTo(account.getId());

        User storedUser = fetchStoredUser(account.getId());

        assertThat(storedUser.getLogin()).isEqualTo("jane");
        assertThat(storedUser.getEmail()).isEqualTo("jane@example.com");
        assertThat(storedUser.getScimUserName()).isEqualTo("Jane.Doe@Example.com");
        assertThat(storedUser.getExternalId()).isEqualTo("ext-1");
        assertThat(storedUser.getFirstName()).isEqualTo("John");
        assertThat(storedUser.getLastName()).isEqualTo("Doe");
        assertThat(storedUser.getIdentityProviderId()).isEqualTo(identityProviderId);
        assertThat(findPasswordHash(account.getId())).isEqualTo(passwordHash);
        assertThat(findAuthorityNames(account.getId())).contains(AuthorityConstants.ADMIN);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = {
        false, true
    })
    void testCreateUserOfAnotherProviderSetsTheActiveStateAndKeepsTheAuthorities(Boolean active) {
        long deletedIdentityProviderId = createIdentityProvider("Entra", "example.org");

        updateDomains(identityProviderId, Set.of("example.net"));
        updateDomains(deletedIdentityProviderId, Set.of("example.com"));

        User account = scimUserFacade.createUser(
            deletedIdentityProviderId, createScimUser("jane@example.com", true));

        scimUserFacade.deactivateUser(deletedIdentityProviderId, account.getId());

        assignAuthority(account.getId(), AuthorityConstants.ADMIN);

        identityProviderService.delete(deletedIdentityProviderId);

        updateDomains(identityProviderId, Set.of("example.com"));

        scimUserFacade.createUser(
            identityProviderId,
            new ScimUser(null, null, null, "jane@example.com", null, null, null, active, null, null));

        User storedUser = fetchStoredUser(account.getId());

        assertThat(storedUser.getIdentityProviderId()).isEqualTo(identityProviderId);
        assertThat(storedUser.isActivated()).isEqualTo(!Boolean.FALSE.equals(active));
        assertThat(findAuthorityNames(account.getId())).contains(AuthorityConstants.ADMIN);
    }

    @Test
    void testCreateUserRefusesAnAccountThatIsAlreadyBound() {
        long otherIdentityProviderId = createIdentityProvider("Entra", "example.org");

        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        updateDomains(identityProviderId, Set.of("example.net"));
        updateDomains(otherIdentityProviderId, Set.of("example.com"));

        ScimUser scimUser = new ScimUser(
            null, null, null, "john@example.com", null, null, null, true, null, null);

        assertThatThrownBy(() -> scimUserFacade.createUser(otherIdentityProviderId, scimUser))
            .isInstanceOf(IdentityProviderConflictException.class);

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getIdentityProviderId()).isEqualTo(identityProviderId);
        assertThat(storedUser.getScimUserName()).isEqualTo("john.doe@example.com");
    }

    @Test
    void testCreateUserRefusesADeactivatedAccountOfTheSameProvider() {
        ScimUser scimUser = createScimUser("jane@example.com", true);

        User account = scimUserFacade.createUser(identityProviderId, scimUser);

        scimUserFacade.deactivateUser(identityProviderId, account.getId());

        assertThatThrownBy(() -> scimUserFacade.createUser(identityProviderId, scimUser))
            .isInstanceOf(IdentityProviderConflictException.class);

        User storedUser = fetchStoredUser(account.getId());

        assertThat(storedUser.isActivated()).isFalse();
    }

    @Test
    void testAUserStaysManagedAfterItsDomainMovedToAnotherIdentityProvider() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        updateDomains(identityProviderId, Set.of("example.net"));

        scimUserFacade.replaceUser(
            identityProviderId, existingUser.getId(),
            new ScimUser(
                null, null, null, "john.doe@example.com", new ScimName(null, "Doe", "Jane"), null,
                List.of(new ScimEmail("john@example.com", "work", true)), true, null, null));

        assertThat(fetchStoredUser(existingUser.getId()).getFirstName()).isEqualTo("Jane");

        scimUserFacade.deactivateUser(
            identityProviderId, existingUser.getId(),
            createPatchRequest(new ScimPatchOperation("replace", "active", "False")));

        assertThat(fetchStoredUser(existingUser.getId()).isActivated()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "john@other.com", "john@sub.example.com", "john@example.com.other.com"
    })
    void testAnEmailOutsideTheDomainsIsRejected(String email) {
        long userCount = userService.countUsers();

        assertScimBadRequest(
            () -> scimUserFacade.createUser(
                identityProviderId, new ScimUser(null, null, null, email, null, null, null, true, null, null)),
            ScimBadRequestException.INVALID_VALUE);
        assertScimBadRequest(
            () -> scimUserFacade.createUser(
                identityProviderId,
                new ScimUser(
                    null, null, null, "john@example.com", null, null, List.of(new ScimEmail(email, "work", true)),
                    true, null, null)),
            ScimBadRequestException.INVALID_VALUE);

        assertThat(userService.countUsers()).isEqualTo(userCount);

        assertChangeRejected(
            ScimBadRequestException.INVALID_VALUE, new ScimPatchOperation("replace", "userName", email));
        assertChangeRejected(
            ScimBadRequestException.INVALID_VALUE,
            new ScimPatchOperation("Replace", "emails[type eq \"work\"].value", email));
    }

    @Test
    void testCreateUserIsRejectedWhenTheIdentityProviderHasNoDomain() {
        updateDomains(identityProviderId, Set.of());

        assertScimBadRequest(
            () -> scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", true)),
            ScimBadRequestException.INVALID_VALUE);
    }

    @Test
    void testAnInvalidEmailIsRejected() {
        assertPatchRejected(
            ScimBadRequestException.INVALID_VALUE,
            new ScimPatchOperation("replace", "emails[type eq \"work\"].value", "not-an-email"));
        assertScimBadRequest(
            () -> scimUserFacade.createUser(identityProviderId, createScimUser("john.doe", true)),
            ScimBadRequestException.INVALID_VALUE);
    }

    @Test
    void testPatchUserReplacesTheWorkEmail() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        scimUserFacade.patchUser(
            identityProviderId, existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation("Replace", "emails[type eq \"work\"].value", "Jane@Example.com")));

        assertThat(fetchStoredUser(existingUser.getId()).getEmail()).isEqualTo("jane@example.com");
        assertThat(userService.fetchUserByEmail("jane@example.com")).isPresent();

        scimUserFacade.patchUser(
            identityProviderId, existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation(
                    "replace", "emails",
                    List.of(
                        Map.of("value", "first@example.com", "type", "home"),
                        Map.of("value", "second@example.com", "type", "work", "primary", true)))));

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getEmail()).isEqualTo("second@example.com");
        assertThat(storedUser.getLogin()).isEqualTo("john.doe@example.com");
        assertThat(storedUser.getScimUserName()).isEqualTo("john.doe@example.com");
    }

    @Test
    void testAnEmailOfAnotherTenantIsRefused() {
        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail("taken@example.com")).thenReturn(List.of("000002"));
        when(tenantService.getTenantIdsByUserLogin("login@example.com")).thenReturn(List.of("000002"));

        long userCount = userService.countUsers();

        for (String userName : List.of("taken@example.com", "login@example.com")) {
            assertThatThrownBy(
                () -> scimUserFacade.createUser(identityProviderId, createScimUser(userName, true)))
                    .isInstanceOf(IdentityProviderConflictException.class);
        }

        assertThat(userService.countUsers()).isEqualTo(userCount);

        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        ScimPatchRequest scimPatchRequest = createPatchRequest(
            new ScimPatchOperation("replace", "name.givenName", "Jane"),
            new ScimPatchOperation("replace", "emails[type eq \"work\"].value", "taken@example.com"));

        assertThatThrownBy(
            () -> scimUserFacade.patchUser(identityProviderId, existingUser.getId(), scimPatchRequest))
                .isInstanceOf(IdentityProviderConflictException.class);
        assertThatThrownBy(
            () -> scimUserFacade.replaceUser(
                identityProviderId, existingUser.getId(), createScimUser("taken@example.com", true)))
                    .isInstanceOf(IdentityProviderConflictException.class);

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getEmail()).isEqualTo("john@example.com");
        assertThat(storedUser.getFirstName()).isEqualTo("John");
        assertThat(storedUser.getScimUserName()).isEqualTo("john.doe@example.com");
    }

    @Test
    void testCreateUserAcceptsAnEmailOfTheCurrentTenant() {
        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail("jane@example.com"))
            .thenReturn(List.of(TenantContext.DEFAULT_TENANT_ID));

        User account = createUnboundUser("jane", "jane@example.com");

        User createdUser = scimUserFacade.createUser(identityProviderId, createScimUser("jane@example.com", true));

        assertThat(createdUser.getId()).isEqualTo(account.getId());

        InOrder inOrder = inOrder(tenantService);

        inOrder.verify(tenantService)
            .lockUserIdentity("jane@example.com");
        inOrder.verify(tenantService)
            .getTenantIdsByUserEmail("jane@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "emails[type eq \"work\"].value", "userName"
    })
    void testPatchUserRefusesAValueOfAnotherUser(String path) {
        createStoredUser("jane@example.com", "jane@example.com");

        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        assertThatThrownBy(
            () -> scimUserFacade.patchUser(
                identityProviderId, existingUser.getId(),
                createPatchRequest(new ScimPatchOperation("replace", path, "Jane@Example.com"))))
                    .isInstanceOfAny(DuplicateKeyException.class, EmailAlreadyUsedException.class);
    }

    @Test
    void testCreateUserRefusesAUserNameThatIsTheLoginOfAnotherAccount() {
        createUnboundUser("jane@example.com", "other@example.com");

        ScimUser scimUser = new ScimUser(
            null, null, null, "Jane@Example.com", null, null, List.of(new ScimEmail("john@example.com", "work", true)),
            true, null, null);

        assertThatThrownBy(() -> scimUserFacade.createUser(identityProviderId, scimUser))
            .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void testCreateUserRejectsAUserNameThatIsTooLongForALogin() {
        String userName = "u".repeat(39) + "@example.com";

        assertScimBadRequest(
            () -> scimUserFacade.createUser(identityProviderId, createScimUser(userName, true)),
            ScimBadRequestException.INVALID_VALUE);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testTheLastActiveAdminIsNotDeactivated(boolean patch) {
        User adminUser = createStoredUser("john.doe@example.com", "john@example.com");

        makeOnlyAdmin(adminUser.getId());

        assertThatThrownBy(() -> deactivateUser(adminUser.getId(), "john.doe@example.com", patch))
            .isInstanceOf(LastActiveAdminException.class);
        assertThatThrownBy(() -> scimUserFacade.deactivateUser(identityProviderId, adminUser.getId()))
            .isInstanceOf(LastActiveAdminException.class);

        assertThat(fetchStoredUser(adminUser.getId()).isActivated()).isTrue();
    }

    @Test
    void testCreateInactiveUserForTheLastActiveAdminBindsNothing() {
        User adminUser = createUnboundUser("jane", "jane@example.com");

        makeOnlyAdmin(adminUser.getId());

        assertThatThrownBy(
            () -> scimUserFacade.createUser(identityProviderId, createScimUser("jane@example.com", false)))
                .isInstanceOf(LastActiveAdminException.class);

        User storedUser = fetchStoredUser(adminUser.getId());

        assertThat(storedUser.isActivated()).isTrue();
        assertThat(storedUser.getIdentityProviderId()).isNull();
        assertThat(storedUser.getScimUserName()).isNull();
    }

    @Test
    void testNoRequestChangesTheAuthorities() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        assignAuthority(existingUser.getId(), AuthorityConstants.ADMIN);

        List<String> authorityNames = findAuthorityNames(existingUser.getId());

        scimUserFacade.replaceUser(
            identityProviderId, existingUser.getId(), createScimUser("john.doe@example.com", true));
        scimUserFacade.patchUser(
            identityProviderId, existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation("replace", "roles", List.of(Map.of("value", "ROLE_USER"))),
                new ScimPatchOperation("replace", "groups", List.of()),
                new ScimPatchOperation("replace", "name.givenName", "Jane")));

        assertThat(findAuthorityNames(existingUser.getId())).isEqualTo(authorityNames)
            .contains(AuthorityConstants.ADMIN);
    }

    private void assertChangeRejected(String scimType, ScimPatchOperation scimPatchOperation) {
        User existingUser = createStoredUser("jane.doe@example.com", "jane.doe@example.com");

        assertScimBadRequest(
            () -> scimUserFacade.patchUser(
                identityProviderId, existingUser.getId(), createPatchRequest(scimPatchOperation)),
            scimType);

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.getEmail()).isEqualTo("jane.doe@example.com");
        assertThat(storedUser.getScimUserName()).isEqualTo("jane.doe@example.com");

        userService.delete(existingUser.getLogin());
    }

    private void assertNotFound(long requestedIdentityProviderId, long userId, ScimPatchRequest scimPatchRequest) {
        ScimUser scimUser = createScimUser("john.doe@example.com", false);

        assertThat(scimUserFacade.fetchUser(requestedIdentityProviderId, userId)).isEmpty();
        assertThat(scimUserFacade.deactivateUser(requestedIdentityProviderId, userId)).isEmpty();
        assertThat(scimUserFacade.deactivateUser(requestedIdentityProviderId, userId, scimUser)).isEmpty();
        assertThat(scimUserFacade.deactivateUser(requestedIdentityProviderId, userId, scimPatchRequest)).isEmpty();
        assertThat(scimUserFacade.replaceUser(requestedIdentityProviderId, userId, scimUser)).isEmpty();
        assertThat(scimUserFacade.patchUser(requestedIdentityProviderId, userId, scimPatchRequest)).isEmpty();
        assertThat(fetchStoredUser(userId).isActivated()).isTrue();
    }

    private void assignAuthority(long userId, String authorityName) {
        jdbcTemplate.update(
            "INSERT INTO user_authority (user_id, authority_id) SELECT ?, id FROM authority WHERE name = ?", userId,
            authorityName);
    }

    private static ScimFilter createFilter(Condition... conditions) {
        return new ScimFilter(List.of(conditions));
    }

    private long createIdentityProvider(String name, String domain) {
        IdentityProvider identityProvider = new IdentityProvider();

        identityProvider.setClientId("client");
        identityProvider.setClientSecret("secret");
        identityProvider.setDomains(Set.of(new IdentityProviderDomain(domain)));
        identityProvider.setIssuerUri("https://idp.example.com");
        identityProvider.setName(name);
        identityProvider.setType("OIDC");

        return Objects.requireNonNull(identityProviderService.create(identityProvider)
            .getId());
    }

    private User createUnboundUser(String login, String email) {
        AdminUserDTO adminUserDTO = new AdminUserDTO();

        adminUserDTO.setEmail(email);
        adminUserDTO.setFirstName("John");
        adminUserDTO.setLastName("Doe");
        adminUserDTO.setLogin(login);

        return userService.create(adminUserDTO);
    }

    private List<String> findAuthorityNames(long userId) {
        return jdbcTemplate.queryForList(
            "SELECT name FROM authority JOIN user_authority ON authority.id = authority_id WHERE user_id = ? " +
                "ORDER BY name",
            String.class, userId);
    }

    private String findPasswordHash(long userId) {
        return jdbcTemplate.queryForObject("SELECT password_hash FROM \"user\" WHERE id = ?", String.class, userId);
    }

    private List<Long> getUserIds(Attribute attribute, String value) {
        return scimUserFacade.getUsers(identityProviderId, createFilter(new Condition(attribute, value)))
            .stream()
            .map(User::getId)
            .toList();
    }

    private void makeOnlyAdmin(long userId) {
        jdbcTemplate.update(
            "DELETE FROM user_authority WHERE authority_id = (SELECT id FROM authority WHERE name = ?)",
            AuthorityConstants.ADMIN);

        assignAuthority(userId, AuthorityConstants.ADMIN);
    }

    private void updateDomains(long updatedIdentityProviderId, Set<String> domains) {
        jdbcTemplate.update(
            "DELETE FROM identity_provider_domain WHERE identity_provider_id = ?", updatedIdentityProviderId);

        for (String domain : domains) {
            jdbcTemplate.update(
                "INSERT INTO identity_provider_domain (identity_provider_id, domain) VALUES (?, ?)",
                updatedIdentityProviderId, domain);
        }
    }

    private void assertPatchRejected(String scimType, ScimPatchOperation... scimPatchOperations) {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        long userId = existingUser.getId();
        ScimPatchRequest scimPatchRequest = createPatchRequest(scimPatchOperations);

        assertScimBadRequest(() -> scimUserFacade.patchUser(identityProviderId, userId, scimPatchRequest), scimType);
        assertScimBadRequest(() -> scimUserFacade.deactivateUser(identityProviderId, userId, scimPatchRequest),
            scimType);
        assertScimBadRequest(() -> ScimUserFacade.validate(scimPatchRequest), scimType);

        User storedUser = fetchStoredUser(userId);

        assertThat(storedUser.getExternalId()).isNull();
        assertThat(storedUser.getFirstName()).isEqualTo("John");
        assertThat(storedUser.getLastName()).isEqualTo("Doe");
        assertThat(storedUser.getScimUserName()).isEqualTo("john.doe@example.com");
        assertThat(storedUser.isActivated()).isTrue();

        userService.delete(storedUser.getLogin());
    }

    private static void assertScimBadRequest(ThrowingCallable throwingCallable, String scimType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ScimBadRequestException.class)
            .hasFieldOrPropertyWithValue("scimType", scimType);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testDeactivationOfAPendingInvitationClearsItsActivationKey(boolean patch) {
        User invitedUser = createStoredUser("john.doe@example.com", "john@example.com");

        invitedUser.setActivated(false);

        userService.save(invitedUser);

        invitedUser.setActivationKey("activation-key");

        userService.save(invitedUser);

        if (patch) {
            scimUserFacade.patchUser(identityProviderId,
                invitedUser.getId(), createPatchRequest(new ScimPatchOperation("replace", "active", false)));
        } else {
            scimUserFacade.replaceUser(identityProviderId, invitedUser.getId(),
                createScimUser("john.doe@example.com", false));
        }

        User storedUser = fetchStoredUser(invitedUser.getId());

        assertThat(storedUser.isActivated()).isFalse();
        assertThat(storedUser.getActivationKey()).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testDeactivationRemovesThePersistentTokensAndAppliesTheOtherAttributes(boolean patch) {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");
        User otherUser = createStoredUser("jane.doe@example.com", "jane@example.com");

        savePersistentToken("john-series", existingUser.getId());
        savePersistentToken("jane-series", otherUser.getId());

        Optional<User> deactivatedUser;

        if (patch) {
            deactivatedUser = scimUserFacade.deactivateUser(identityProviderId,
                existingUser.getId(),
                createPatchRequest(
                    new ScimPatchOperation("replace", "externalId", "ext-1"),
                    new ScimPatchOperation("replace", "active", false),
                    new ScimPatchOperation("replace", "userName", "john.smith@example.com")));
        } else {
            deactivatedUser = scimUserFacade.deactivateUser(identityProviderId,
                existingUser.getId(), createScimUser("john.smith@example.com", "ext-1", false));
        }

        assertThat(deactivatedUser)
            .map(User::isActivated)
            .contains(false);

        User storedUser = fetchStoredUser(existingUser.getId());

        assertThat(storedUser.isActivated()).isFalse();
        assertThat(storedUser.getExternalId()).isEqualTo("ext-1");
        assertThat(storedUser.getScimUserName()).isEqualTo("john.smith@example.com");
        assertThat(countPersistentTokens(existingUser.getId())).isZero();
        assertThat(countPersistentTokens(otherUser.getId())).isOne();
    }

    @Test
    void testPatchThatEndsWithAnActiveUserKeepsThePersistentTokens() {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        savePersistentToken("john-series", existingUser.getId());

        scimUserFacade.patchUser(identityProviderId,
            existingUser.getId(),
            createPatchRequest(
                new ScimPatchOperation("replace", "active", false),
                new ScimPatchOperation("replace", "active", true)));

        assertThat(fetchStoredUser(existingUser.getId()).isActivated()).isTrue();
        assertThat(countPersistentTokens(existingUser.getId())).isOne();
    }

    @Test
    void testCreateUserWithActiveFalseReturnsTheStoredVersion() {
        User createdUser = scimUserFacade.createUser(identityProviderId, createScimUser("john.doe@example.com", false));

        User storedUser = fetchStoredUser(createdUser.getId());

        assertThat(createdUser.isActivated()).isFalse();
        assertThat(createdUser.getVersion()).isEqualTo(storedUser.getVersion());
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testDeactivationOfAnInactiveUserRemovesTheLeftPersistentTokens(boolean patch) {
        User existingUser = createStoredUser("john.doe@example.com", "john@example.com");

        savePersistentToken("john-series", existingUser.getId());

        jdbcTemplate.update("UPDATE \"user\" SET activated = false WHERE id = ?", existingUser.getId());

        deactivateUser(existingUser.getId(), "john.doe@example.com", patch);

        assertThat(countPersistentTokens(existingUser.getId())).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void testDeactivationIsNotLostToAConcurrentChangeOfTheUser(boolean patch) throws Exception {
        User existingUser = createStoredUser("concurrent.user@example.com", "concurrent.user@example.com");

        long userId = existingUser.getId();

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<?> deactivationFuture = transactionTemplate.execute(transactionStatus -> {
                jdbcTemplate.update(
                    "UPDATE \"user\" SET lang_key = 'fr', version = version + 1 WHERE id = ?", userId);

                Future<?> future =
                    executorService.submit(() -> deactivateUser(userId, "concurrent.user@example.com", patch));

                await().atMost(Duration.ofSeconds(20))
                    .untilAsserted(() -> assertThat(countBlockedBackends()).isPositive());

                return future;
            });

            deactivationFuture.get(60, TimeUnit.SECONDS);

            User storedUser = fetchStoredUser(userId);

            assertThat(storedUser.isActivated()).isFalse();
            assertThat(storedUser.getLangKey()).isEqualTo("fr");
        } finally {
            userService.delete("concurrent.user@example.com");
            identityProviderService.delete(identityProviderId);
        }
    }

    private int countBlockedBackends() {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pg_stat_activity WHERE cardinality(pg_blocking_pids(pid)) > 0", Integer.class);

        return Objects.requireNonNull(count);
    }

    private void deactivateUser(long userId, String userName, boolean patch) {
        if (patch) {
            scimUserFacade.patchUser(identityProviderId,
                userId, createPatchRequest(new ScimPatchOperation("replace", "active", false)));
        } else {
            scimUserFacade.replaceUser(identityProviderId, userId, createScimUser(userName, false));
        }
    }

    private int countPersistentTokens(long userId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM persistent_token WHERE user_id = ?", Integer.class, userId);

        return Objects.requireNonNull(count);
    }

    private void savePersistentToken(String series, long userId) {
        jdbcTemplate.update(
            "INSERT INTO persistent_token (series, user_id, token_value, token_date) VALUES (?, ?, 'value', now())",
            series, userId);
    }

    private User createStoredUser(String login, String email) {
        AdminUserDTO adminUserDTO = new AdminUserDTO();

        adminUserDTO.setEmail(email);
        adminUserDTO.setFirstName("John");
        adminUserDTO.setImageUrl("https://example.com/john.png");
        adminUserDTO.setLangKey("de");
        adminUserDTO.setLastName("Doe");
        adminUserDTO.setLogin(login);

        User user = userService.create(adminUserDTO);

        return userService.bindIdentityProvider(user.getId(), identityProviderId, login, true);
    }

    private void assertSocialSignInIsRefused(String email) {
        assertThatThrownBy(() -> signIn(email)).isInstanceOf(IllegalStateException.class);

        assertThat(userService.fetchUserByEmail(email)).map(User::isActivated)
            .contains(false);
    }

    private User saveInvitedUser(String login, String email) {
        AdminUserDTO adminUserDTO = new AdminUserDTO();

        adminUserDTO.setEmail(email);
        adminUserDTO.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        adminUserDTO.setLogin(login);

        User user = userService.registerUser(adminUserDTO, "registration-password");

        user.setInvited(true);

        userService.save(user);

        return user;
    }

    private User signIn(String email) {
        return userService.findOrCreateSocialUser(
            email, "John", "Doe", null, "SSO", "subject", true, "ROLE_USER", identityProviderId);
    }

    private User fetchStoredUser(long id) {
        return userService.fetchUser(id)
            .orElseThrow();
    }

    private static Stream<ScimUser> unstorableScimUsers() {
        List<ScimEmail> emails = List.of(new ScimEmail("john@example.com", "work", true));

        return Stream.of(
            new ScimUser(null, null, "x".repeat(256), "john.doe@example.com", null, null, emails, true, null, null),
            new ScimUser(null, null, null, "u".repeat(244) + "@example.com", null, null, emails, true, null, null),
            new ScimUser(
                null, null, null, "john.doe@example.com", null, null,
                List.of(new ScimEmail("e".repeat(180) + "@example.com", "work", true)), true, null, null),
            new ScimUser(
                null, null, null, "john.doe@example.com", new ScimName(null, null, "g".repeat(51)), null, emails, true,
                null,
                null),
            new ScimUser(
                null, null, null, "john.doe@example.com", new ScimName(null, "f".repeat(51), null), null, emails, true,
                null,
                null),
            new ScimUser(null, null, null, "john@@example.com", null, null, emails, true, null, null),
            new ScimUser(null, null, null, "john doe@example.com", null, null, emails, true, null, null),
            new ScimUser(null, null, null, null, null, null, emails, true, null, null));
    }

    private static ScimPatchRequest createPatchRequest(ScimPatchOperation... scimPatchOperations) {
        return new ScimPatchRequest(
            List.of("urn:ietf:params:scim:api:messages:2.0:PatchOp"), Arrays.asList(scimPatchOperations));
    }

    private static ScimUser createScimUser(String userName, boolean active) {
        return createScimUser(userName, null, active);
    }

    private static ScimUser createScimUser(String userName, String externalId, boolean active) {
        return new ScimUser(
            List.of(ScimUser.SCHEMA), null, externalId, userName, null, null,
            List.of(new ScimEmail(userName.toLowerCase(Locale.ROOT), "work", true)), active, null,
            null);
    }

    private static ScimUser createScimUserWithEmail(String userName, String email) {
        return new ScimUser(
            List.of(ScimUser.SCHEMA), null, null, userName, null, null, List.of(new ScimEmail(email, "work", true)),
            true, null, null);
    }

    private static User createUser(boolean activated) {
        User user = new User();

        user.setActivated(activated);
        user.setLogin("john.doe@example.com");

        return user;
    }
}
