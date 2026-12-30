/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.domain.ScimGroupMember;
import com.bytechef.ee.platform.user.domain.ScimGroupUpdate;
import com.bytechef.ee.platform.user.scim.config.ScimIntTestConfiguration;
import com.bytechef.ee.platform.user.scim.exception.ScimBadRequestException;
import com.bytechef.ee.platform.user.scim.filter.ScimGroupFilter;
import com.bytechef.ee.platform.user.scim.model.ScimEmail;
import com.bytechef.ee.platform.user.scim.model.ScimGroupResource;
import com.bytechef.ee.platform.user.scim.model.ScimMember;
import com.bytechef.ee.platform.user.scim.model.ScimPatchOperation;
import com.bytechef.ee.platform.user.scim.model.ScimPatchRequest;
import com.bytechef.ee.platform.user.scim.model.ScimUser;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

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
class ScimGroupFacadeIntTest {

    private long identityProviderId;

    @Autowired
    private IdentityProviderService identityProviderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long otherIdentityProviderId;

    @Autowired
    private ScimGroupFacade scimGroupFacade;

    @Autowired
    private ScimUserFacade scimUserFacade;

    @Autowired
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        identityProviderId = createIdentityProvider("Okta", "example.com");
        otherIdentityProviderId = createIdentityProvider("Entra", "example.org");
    }

    @Test
    void testCreateGroupKeepsTheUsersOfTheIdentityProvider() {
        long annaId = createUser(identityProviderId, "anna@example.com");
        long bertId = createUser(otherIdentityProviderId, "bert@example.org");

        ScimGroupUpdate scimGroupUpdate = scimGroupFacade.createGroup(
            identityProviderId, createResource("Finance", "ext-1", annaId, bertId, Long.MAX_VALUE, "group-1"));

        ScimGroup scimGroup = scimGroupUpdate.scimGroup();

        assertThat(scimGroupUpdate.skippedMembers()).isEqualTo(3);
        assertThat(scimGroup.getExternalId()).isEqualTo("ext-1");
        assertThat(scimGroupFacade.getMembers(identityProviderId, List.of(scimGroup.getId())))
            .containsExactly(new ScimGroupMember(scimGroup.getId(), annaId, "anna@example.com"));
    }

    @Test
    void testANestedGroupWithTheIdOfAUserIsSkipped() {
        String annaId = String.valueOf(createUser(identityProviderId, "anna@example.com"));
        String bertId = String.valueOf(createUser(identityProviderId, "bert@example.com"));

        List<ScimMember> scimMembers = List.of(
            new ScimMember(annaId, null, "Group", null), new ScimMember(bertId, "../Users/" + bertId, "User", null));

        ScimGroupUpdate scimGroupUpdate = scimGroupFacade.createGroup(
            identityProviderId,
            new ScimGroupResource(List.of(ScimGroupResource.SCHEMA), null, null, "Finance", scimMembers, null));

        ScimGroup scimGroup = scimGroupUpdate.scimGroup();

        assertThat(scimGroupUpdate.skippedMembers()).isEqualTo(1);
        assertThat(getMemberIds(scimGroup.getId())).containsExactly(Long.valueOf(bertId));

        Map<String, String> nestedGroup = Map.of(
            "value", annaId, "$ref", "https://bytechef.example.com/api/scim/v2/Groups/" + annaId);

        scimGroupUpdate = scimGroupFacade.patchGroup(
            identityProviderId, scimGroup.getId(),
            createPatchRequest(new ScimPatchOperation("add", "members", List.of(nestedGroup))))
            .orElseThrow();

        assertThat(scimGroupUpdate.skippedMembers()).isEqualTo(1);
        assertThat(getMemberIds(scimGroup.getId())).containsExactly(Long.valueOf(bertId));
    }

    @Test
    void testGetGroupsFiltersByNameAndExternalId() {
        ScimGroup financeScimGroup = createGroup(identityProviderId, "Finance", "ext-1");
        ScimGroup salesScimGroup = createGroup(identityProviderId, "Sales", "ext-1");

        createGroup(otherIdentityProviderId, "Finance", "ext-1");

        assertThat(getGroups("FINANCE", null)).containsExactly(financeScimGroup);
        assertThat(getGroups(null, "ext-1")).containsExactly(financeScimGroup, salesScimGroup);
        assertThat(getGroups("sales", "ext-1")).containsExactly(salesScimGroup);
        assertThat(getGroups("sales", "ext-2")).isEmpty();
        assertThat(getGroups("unknown", null)).isEmpty();
        assertThat(getGroups(null, "EXT-1")).isEmpty();
        assertThat(scimGroupFacade.countGroups(identityProviderId)).isEqualTo(2);
        assertThat(scimGroupFacade.getGroups(identityProviderId, PageRequest.of(0, 10)))
            .containsExactlyInAnyOrder(financeScimGroup, salesScimGroup);
    }

    @Test
    void testReplaceGroupReplacesTheNameTheExternalIdAndTheMembers() {
        long annaId = createUser(identityProviderId, "anna@example.com");
        long bertId = createUser(identityProviderId, "bert@example.com");

        ScimGroup scimGroup = createGroup(identityProviderId, "Finance", "ext-1", annaId);

        long id = scimGroup.getId();

        assertThat(
            scimGroupFacade.replaceGroup(identityProviderId, id, createResource("Accounting", "ext-2", bertId)))
                .isPresent();

        assertThat(getMemberIds(id)).containsExactly(bertId);
        assertThat(scimGroupFacade.fetchGroup(identityProviderId, id))
            .get()
            .returns("Accounting", ScimGroup::getDisplayName)
            .returns("ext-2", ScimGroup::getExternalId);

        ScimGroupResource scimGroupResource = new ScimGroupResource(null, null, null, "Accounting", null, null);

        assertThat(scimGroupFacade.replaceGroup(identityProviderId, id, scimGroupResource)).isPresent();

        assertThat(getMemberIds(id)).isEmpty();
        assertThat(scimGroupFacade.fetchGroup(identityProviderId, id))
            .get()
            .returns(null, ScimGroup::getExternalId);
    }

    @Test
    void testPatchGroupAppliesTheOperationsInTheirOrder() {
        long annaId = createUser(identityProviderId, "anna@example.com");
        long bertId = createUser(identityProviderId, "bert@example.com");
        long carlId = createUser(identityProviderId, "carl@example.com");
        long doraId = createUser(otherIdentityProviderId, "dora@example.org");

        ScimGroup scimGroup = createGroup(identityProviderId, "Finance", "ext-1", annaId, bertId);

        ScimPatchRequest scimPatchRequest = createPatchRequest(
            new ScimPatchOperation("remove", "members[value eq \"" + annaId + "\"]", null),
            new ScimPatchOperation(
                "add", "members",
                List.of(Map.of("value", String.valueOf(carlId)), Map.of("value", String.valueOf(doraId)))),
            new ScimPatchOperation("replace", null, Map.of("id", "5", "displayName", "Accounting")));

        ScimGroupUpdate scimGroupUpdate = scimGroupFacade.patchGroup(
            identityProviderId, scimGroup.getId(), scimPatchRequest)
            .orElseThrow();

        assertThat(scimGroupUpdate)
            .returns(1, ScimGroupUpdate::addedMembers)
            .returns(1, ScimGroupUpdate::removedMembers)
            .returns(1, ScimGroupUpdate::skippedMembers);
        assertThat(getMemberIds(scimGroup.getId())).containsExactly(bertId, carlId);
        assertThat(scimGroupFacade.fetchGroup(identityProviderId, scimGroup.getId()))
            .get()
            .returns("Accounting", ScimGroup::getDisplayName)
            .returns("ext-1", ScimGroup::getExternalId);
    }

    @Test
    void testARefusedPatchChangesNothing() {
        long annaId = createUser(identityProviderId, "anna@example.com");

        ScimGroup scimGroup = createGroup(identityProviderId, "Finance", null, annaId);

        ScimPatchRequest scimPatchRequest = createPatchRequest(
            new ScimPatchOperation("remove", "members", null), new ScimPatchOperation("replace", "description", "x"));

        assertThatThrownBy(
            () -> scimGroupFacade.patchGroup(identityProviderId, scimGroup.getId(), scimPatchRequest))
                .isInstanceOf(ScimBadRequestException.class)
                .extracting("scimType")
                .isEqualTo(ScimBadRequestException.INVALID_PATH);

        assertThat(getMemberIds(scimGroup.getId())).containsExactly(annaId);
    }

    @Test
    void testAGroupOfAnotherIdentityProviderIsNotReached() {
        ScimGroup scimGroup = createGroup(identityProviderId, "Finance", null);

        long id = scimGroup.getId();

        assertThat(scimGroupFacade.deleteGroup(otherIdentityProviderId, id)).isFalse();
        assertThat(scimGroupFacade.fetchGroup(otherIdentityProviderId, id)).isEmpty();
        assertThat(scimGroupFacade.replaceGroup(otherIdentityProviderId, id, createResource("Other", null))).isEmpty();
        assertThat(
            scimGroupFacade.patchGroup(
                otherIdentityProviderId, id,
                createPatchRequest(new ScimPatchOperation("replace", "displayName", "Other")))).isEmpty();
        assertThat(scimGroupFacade.fetchGroup(identityProviderId, id))
            .get()
            .returns("Finance", ScimGroup::getDisplayName);
    }

    @Test
    void testANameThatIsTakenIsRefused() {
        createGroup(identityProviderId, "Finance", null);
        createGroup(otherIdentityProviderId, "Finance", null);

        assertThatThrownBy(() -> createGroup(identityProviderId, "finance", null))
            .isInstanceOf(DuplicateKeyException.class);
    }

    @ParameterizedTest
    @MethodSource("invalidResources")
    void testAnInvalidGroupIsRefused(ScimGroupResource scimGroupResource) {
        assertThatThrownBy(() -> ScimGroupFacade.validate(scimGroupResource))
            .isInstanceOf(ScimBadRequestException.class)
            .extracting("scimType")
            .isEqualTo(ScimBadRequestException.INVALID_VALUE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Finance", "ROLE_ADMIN", "ROLE_USER"
    })
    void testAGroupGivesNoAuthority(String displayName) {
        long annaId = createUser(identityProviderId, "anna@example.com");

        List<Map<String, Object>> authorities = getRows("SELECT * FROM authority ORDER BY id");
        List<Map<String, Object>> userAuthorities = getRows(
            "SELECT * FROM user_authority ORDER BY user_id, authority_id");

        ScimGroup scimGroup = createGroup(identityProviderId, displayName, null, annaId);

        scimGroupFacade.replaceGroup(
            identityProviderId, scimGroup.getId(), createResource(displayName + "_2", null, annaId));
        scimGroupFacade.patchGroup(
            identityProviderId, scimGroup.getId(),
            createPatchRequest(
                new ScimPatchOperation("replace", "displayName", displayName),
                new ScimPatchOperation("remove", "members", null)));
        scimGroupFacade.deleteGroup(identityProviderId, scimGroup.getId());

        assertThat(getRows("SELECT * FROM authority ORDER BY id")).isEqualTo(authorities);
        assertThat(getRows("SELECT * FROM user_authority ORDER BY user_id, authority_id")).isEqualTo(userAuthorities);
    }

    @Test
    void testADeactivatedUserStaysAMember() {
        long annaId = createUser(identityProviderId, "anna@example.com");

        ScimGroup scimGroup = createGroup(identityProviderId, "Finance", null, annaId);

        scimUserFacade.deactivateUser(identityProviderId, annaId);

        assertThat(getMemberIds(scimGroup.getId())).containsExactly(annaId);

        scimGroupFacade.replaceGroup(
            identityProviderId, scimGroup.getId(), createResource("Finance", null, annaId));

        assertThat(getMemberIds(scimGroup.getId())).containsExactly(annaId);
    }

    @Test
    void testARevokedKeyKeepsTheGroupsAndADeletedIdentityProviderRemovesThem() {
        long annaId = createUser(identityProviderId, "anna@example.com");
        ScimGroup scimGroup = createGroup(identityProviderId, "Finance", null, annaId);
        ScimGroup otherScimGroup = createGroup(otherIdentityProviderId, "Finance", null);

        identityProviderService.generateScimKey(identityProviderId);
        identityProviderService.revokeScimKey(identityProviderId);

        assertThat(getMemberIds(scimGroup.getId())).containsExactly(annaId);

        identityProviderService.delete(identityProviderId);

        assertThat(scimGroupFacade.fetchGroup(identityProviderId, scimGroup.getId())).isEmpty();
        assertThat(scimGroupFacade.fetchGroup(otherIdentityProviderId, otherScimGroup.getId())).isPresent();
        assertThat(getRows("SELECT * FROM scim_group_member")).isEmpty();
        assertThat(userService.fetchUser(annaId)).isPresent();
    }

    @Test
    void testADeletedUserLeavesTheGroups() {
        long annaId = createUser(identityProviderId, "anna@example.com");
        long bertId = createUser(identityProviderId, "bert@example.com");

        ScimGroup scimGroup = createGroup(identityProviderId, "Finance", null, annaId, bertId);

        userService.delete("anna@example.com");

        assertThat(getMemberIds(scimGroup.getId())).containsExactly(bertId);
    }

    private ScimGroup createGroup(
        long groupIdentityProviderId, String displayName, String externalId, Object... memberIds) {

        ScimGroupUpdate scimGroupUpdate = scimGroupFacade.createGroup(
            groupIdentityProviderId, createResource(displayName, externalId, memberIds));

        return scimGroupUpdate.scimGroup();
    }

    private long createIdentityProvider(String name, String domain) {
        IdentityProvider identityProvider = new IdentityProvider();

        identityProvider.setClientId("client-id");
        identityProvider.setClientSecret("client-secret");
        identityProvider.setDomains(Set.of(new IdentityProviderDomain(domain)));
        identityProvider.setIssuerUri("https://idp.example.com");
        identityProvider.setName(name);
        identityProvider.setType("OIDC");

        IdentityProvider createdIdentityProvider = identityProviderService.create(identityProvider);

        return createdIdentityProvider.getId();
    }

    private static ScimPatchRequest createPatchRequest(ScimPatchOperation... scimPatchOperations) {
        return new ScimPatchRequest(
            List.of("urn:ietf:params:scim:api:messages:2.0:PatchOp"), List.of(scimPatchOperations));
    }

    private static ScimGroupResource createResource(String displayName, String externalId, Object... memberIds) {
        List<ScimMember> scimMembers = Arrays.stream(memberIds)
            .map(memberId -> new ScimMember(String.valueOf(memberId), null, null, null))
            .toList();

        return new ScimGroupResource(
            List.of(ScimGroupResource.SCHEMA), null, externalId, displayName, scimMembers, null);
    }

    private long createUser(long userIdentityProviderId, String email) {
        User user = scimUserFacade.createUser(
            userIdentityProviderId,
            new ScimUser(
                List.of(ScimUser.SCHEMA), null, null, email, null, null, List.of(new ScimEmail(email, "work", true)),
                true, null, null));

        return user.getId();
    }

    private List<ScimGroup> getGroups(String displayName, String externalId) {
        return scimGroupFacade.getGroups(identityProviderId, new ScimGroupFilter(displayName, externalId));
    }

    private List<Long> getMemberIds(long id) {
        return scimGroupFacade.getMembers(identityProviderId, List.of(id))
            .stream()
            .map(ScimGroupMember::userId)
            .toList();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<Map<String, Object>> getRows(String query) {
        return jdbcTemplate.queryForList(query);
    }

    private static Stream<ScimGroupResource> invalidResources() {
        return Stream.of(
            createResource(null, null), createResource(" ", null), createResource("x".repeat(256), null),
            createResource("\u0130".repeat(200), null), createResource("Finance", "x".repeat(256)),
            createResource("Finance", null, " "),
            new ScimGroupResource(null, null, null, "Finance", Arrays.asList((ScimMember) null), null),
            new ScimGroupResource(
                null, null, null, "Finance", List.of(new ScimMember(null, null, null, "Anna")), null));
    }
}
