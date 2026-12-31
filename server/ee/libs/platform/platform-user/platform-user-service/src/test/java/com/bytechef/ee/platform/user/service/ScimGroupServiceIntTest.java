/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.domain.ScimGroupContent;
import com.bytechef.ee.platform.user.domain.ScimGroupMember;
import com.bytechef.ee.platform.user.domain.ScimGroupSummary;
import com.bytechef.ee.platform.user.domain.ScimGroupUpdate;
import com.bytechef.ee.platform.user.event.ScimGroupsChangedEvent;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RecordApplicationEvents
@SpringBootTest(
    classes = IdentityProviderServiceIntTest.IdentityProviderServiceTestConfiguration.class,
    properties = {
        "bytechef.edition=ee",
        "spring.liquibase.change-log=classpath:config/liquibase/platform-user-audit-testint.xml"
    })
@Import({
    PostgreSQLContainerConfiguration.class, ScimGroupServiceImpl.class
})
class ScimGroupServiceIntTest {

    private static final long UNKNOWN_ID = 987654321L;

    @Autowired
    private ApplicationEvents applicationEvents;

    private long identityProviderId;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long otherIdentityProviderId;

    @Autowired
    private ScimGroupService scimGroupService;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        identityProviderId = createIdentityProvider("Okta");
        otherIdentityProviderId = createIdentityProvider("Entra");
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM \"user\" WHERE login LIKE 'scim-group-%'");
        jdbcTemplate.update(
            "DELETE FROM identity_provider WHERE id IN (?, ?)", identityProviderId, otherIdentityProviderId);
    }

    @Test
    void testCreateKeepsOnlyTheUsersOfTheIdentityProvider() {
        long annaId = createUser("anna", identityProviderId);
        long bertId = createUser("bert", otherIdentityProviderId);
        long carlId = createUser("carl", null);

        ScimGroupUpdate scimGroupUpdate = create(
            identityProviderId, "Finance", toMemberIds(annaId, bertId, carlId, UNKNOWN_ID), "group", "", "0" + annaId,
            "99999999999999999999");

        ScimGroup scimGroup = scimGroupUpdate.scimGroup();

        assertThat(scimGroupUpdate.addedMembers()).isOne();
        assertThat(scimGroupUpdate.removedMembers()).isZero();
        assertThat(scimGroupUpdate.skippedMembers()).isEqualTo(7);
        assertThat(scimGroup.getDisplayName()).isEqualTo("Finance");
        assertThat(scimGroup.getExternalId()).isEqualTo("external-Finance");
        assertThat(scimGroup.getCreatedDate()).isNotNull();
        assertThat(scimGroupService.getMembers(identityProviderId, List.of(scimGroup.getId())))
            .containsExactly(new ScimGroupMember(scimGroup.getId(), annaId, "anna@example.com"));
    }

    @Test
    void testAGroupNameIsUniqueInItsIdentityProvider() {
        ScimGroup scimGroup = createGroup(identityProviderId, "Finance");
        ScimGroup otherScimGroup = createGroup(otherIdentityProviderId, "Finance");

        ScimGroup salesScimGroup = createGroup(identityProviderId, "Sales");

        assertThatThrownBy(() -> createGroup(identityProviderId, "FINANCE")).isInstanceOf(DuplicateKeyException.class);
        assertThatThrownBy(() -> rename(salesScimGroup, "finance")).isInstanceOf(DuplicateKeyException.class);

        assertThat(rename(scimGroup, "FINANCE").getDisplayName()).isEqualTo("FINANCE");
        assertThat(scimGroupService.fetchGroupByDisplayName(identityProviderId, "finance"))
            .contains(scimGroup);
        assertThat(scimGroupService.fetchGroupByDisplayName(otherIdentityProviderId, "finance"))
            .contains(otherScimGroup);
        assertThat(scimGroupService.fetchGroupByDisplayName(identityProviderId, "nobody")).isEmpty();
    }

    @Test
    void testAGroupIsReachedOnlyThroughItsIdentityProvider() {
        long annaId = createUser("anna", identityProviderId);

        ScimGroupUpdate scimGroupUpdate = create(identityProviderId, "Finance", toMemberIds(annaId));

        ScimGroup scimGroup = scimGroupUpdate.scimGroup();
        long id = scimGroup.getId();

        assertThat(scimGroupService.countGroups(otherIdentityProviderId)).isZero();
        assertThat(scimGroupService.delete(otherIdentityProviderId, id)).isFalse();
        assertThat(scimGroupService.fetchGroup(otherIdentityProviderId, id)).isEmpty();
        assertThat(scimGroupService.getGroups(otherIdentityProviderId, PageRequest.of(0, 10))).isEmpty();
        assertThat(scimGroupService.getGroupsByExternalId(otherIdentityProviderId, "external-Finance")).isEmpty();
        assertThat(scimGroupService.getMembers(otherIdentityProviderId, List.of(id))).isEmpty();
        assertThat(
            scimGroupService.update(
                otherIdentityProviderId, id, scimGroupContent -> new ScimGroupContent("Other", null, Set.of())))
                    .isEmpty();

        assertThat(scimGroupService.countGroups(identityProviderId)).isOne();
        assertThat(scimGroupService.fetchGroup(identityProviderId, id))
            .map(ScimGroup::getDisplayName)
            .contains("Finance");
        assertThat(scimGroupService.getGroupsByExternalId(identityProviderId, "external-Finance"))
            .containsExactly(scimGroup);
        assertThat(getMemberIds(id)).containsExactly(annaId);
        assertThat(scimGroupService.delete(identityProviderId, id)).isTrue();
        assertThat(scimGroupService.delete(identityProviderId, id)).isFalse();
    }

    @Test
    void testGetGroupsReturnsAPageOfTheGroupsOfTheIdentityProvider() {
        createGroup(identityProviderId, "Finance");
        createGroup(otherIdentityProviderId, "Legal");

        ScimGroup scimGroup = createGroup(identityProviderId, "Sales");

        Page<ScimGroup> scimGroupPage = scimGroupService.getGroups(
            identityProviderId, PageRequest.of(1, 1, Sort.by("id")));

        assertThat(scimGroupPage.getTotalElements()).isEqualTo(2);
        assertThat(scimGroupPage).containsExactly(scimGroup);
        assertThat(scimGroupService.getMembers(identityProviderId, List.of())).isEmpty();
    }

    @Test
    void testUpdateWritesOnlyTheDifference() {
        long annaId = createUser("anna", identityProviderId);
        long bertId = createUser("bert", identityProviderId);
        long carlId = createUser("carl", identityProviderId);
        long doraId = createUser("dora", otherIdentityProviderId);

        ScimGroupUpdate createdScimGroupUpdate = create(identityProviderId, "Finance", toMemberIds(annaId, bertId));

        ScimGroup scimGroup = createdScimGroupUpdate.scimGroup();

        ScimGroupUpdate scimGroupUpdate = replaceMembers(scimGroup, toMemberIds(bertId, carlId, doraId));

        assertThat(scimGroupUpdate.addedMembers()).isOne();
        assertThat(scimGroupUpdate.removedMembers()).isOne();
        assertThat(scimGroupUpdate.skippedMembers()).isOne();
        assertThat(getMemberIds(scimGroup.getId())).containsExactly(bertId, carlId);

        ScimGroup changedScimGroup = fetchGroup(scimGroup.getId());

        assertThat(changedScimGroup.getVersion()).isEqualTo(scimGroup.getVersion() + 1);

        ScimGroupUpdate repeatedScimGroupUpdate = replaceMembers(scimGroup, toMemberIds(bertId, carlId));

        assertThat(repeatedScimGroupUpdate.addedMembers()).isZero();
        assertThat(repeatedScimGroupUpdate.removedMembers()).isZero();

        ScimGroup unchangedScimGroup = fetchGroup(scimGroup.getId());

        assertThat(unchangedScimGroup.getVersion()).isEqualTo(changedScimGroup.getVersion());
        assertThat(unchangedScimGroup.getLastModifiedDate()).isEqualTo(changedScimGroup.getLastModifiedDate());
    }

    @Test
    void testOnlyChangedMembersAndDeletedGroupsAreAnnounced() {
        long userId = createUser("announced", identityProviderId);
        ScimGroup scimGroup = createGroup(identityProviderId, "Announced");

        rename(scimGroup, "Renamed");

        assertThat(applicationEvents.stream(ScimGroupsChangedEvent.class)).isEmpty();

        replaceMembers(scimGroup, toMemberIds(userId));
        replaceMembers(scimGroup, toMemberIds(userId));

        assertThat(applicationEvents.stream(ScimGroupsChangedEvent.class))
            .containsExactly(new ScimGroupsChangedEvent(identityProviderId, false));

        scimGroupService.delete(otherIdentityProviderId, scimGroup.getId());
        scimGroupService.delete(identityProviderId, scimGroup.getId());

        assertThat(applicationEvents.stream(ScimGroupsChangedEvent.class))
            .containsExactly(
                new ScimGroupsChangedEvent(identityProviderId, false),
                new ScimGroupsChangedEvent(identityProviderId, true));
    }

    @Test
    void testGroupSummariesCountTheMembersOfEveryGroupOfTheProvider() {
        ScimGroup scimGroup = createGroup(identityProviderId, "Writers");
        ScimGroup emptyScimGroup = createGroup(identityProviderId, "editors");

        createGroup(otherIdentityProviderId, "Other");
        replaceMembers(
            scimGroup,
            toMemberIds(createUser("summary-1", identityProviderId), createUser("summary-2", identityProviderId)));

        assertThat(scimGroupService.getGroupSummaries(identityProviderId)).containsExactly(
            new ScimGroupSummary(emptyScimGroup.getId(), "editors", 0),
            new ScimGroupSummary(scimGroup.getId(), "Writers", 2));
    }

    @Test
    void testConcurrentUpdatesOfAGroupLoseNoMember() throws Exception {
        int updateCount = 24;
        List<Long> removedUserIds = createUsers("removed", updateCount);
        List<Long> addedUserIds = createUsers("added", updateCount);

        ScimGroupUpdate scimGroupUpdate = create(
            identityProviderId, "Finance", toMemberIds(removedUserIds.toArray(Long[]::new)));

        ScimGroup scimGroup = scimGroupUpdate.scimGroup();
        long id = scimGroup.getId();

        CountDownLatch countDownLatch = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < updateCount; i++) {
                String addedMemberId = String.valueOf(addedUserIds.get(i));
                String removedMemberId = String.valueOf(removedUserIds.get(i));

                futures.add(executorService.submit(() -> {
                    assertThat(countDownLatch.await(30, TimeUnit.SECONDS)).isTrue();

                    return scimGroupService.update(identityProviderId, id, scimGroupContent -> {
                        Set<String> memberIds = new HashSet<>(scimGroupContent.memberIds());

                        memberIds.add(addedMemberId);
                        memberIds.remove(removedMemberId);

                        return new ScimGroupContent(
                            scimGroupContent.displayName(), scimGroupContent.externalId(), memberIds);
                    });
                }));
            }

            countDownLatch.countDown();

            for (Future<?> future : futures) {
                future.get(60, TimeUnit.SECONDS);
            }
        }

        assertThat(getMemberIds(id)).containsExactlyInAnyOrderElementsOf(addedUserIds);
        assertThat(fetchGroup(id).getVersion()).isEqualTo(scimGroup.getVersion() + updateCount);
    }

    @Test
    void testALargeGroupIsStoredAndReplaced() {
        int userCount = 66_000;

        jdbcTemplate.update(
            "INSERT INTO \"user\" (login, email, activated, password_hash, identity_provider_id, scim_user_name, " +
                "scim_user_name_key, created_by, last_modified_by, created_date, last_modified_date, version, uuid) " +
                "SELECT 'scim-group-' || n, n || '@example.com', true, 'hash', ?, n || '@example.com', " +
                "n || '@example.com', 'system', 'system', now(), now(), 0, gen_random_uuid() " +
                "FROM generate_series(1, ?) n",
            identityProviderId, userCount);

        jdbcTemplate.execute("ANALYZE \"user\"");

        List<Long> userIds = jdbcTemplate.queryForList(
            "SELECT id FROM \"user\" WHERE identity_provider_id = ? ORDER BY id", Long.class, identityProviderId);

        ScimGroupUpdate scimGroupUpdate = create(
            identityProviderId, "Everyone", toMemberIds(userIds.toArray(Long[]::new)));

        ScimGroup scimGroup = scimGroupUpdate.scimGroup();

        assertThat(scimGroupUpdate.addedMembers()).isEqualTo(userCount);
        assertThat(getMemberIds(scimGroup.getId())).isEqualTo(userIds);

        ScimGroupUpdate replacedScimGroupUpdate = replaceMembers(scimGroup, toMemberIds(userIds.getFirst()));

        assertThat(replacedScimGroupUpdate.removedMembers()).isEqualTo(userCount - 1);
        assertThat(getMemberIds(scimGroup.getId())).containsExactly(userIds.getFirst());
    }

    @Test
    void testDeletingTheIdentityProviderOrAUserRemovesTheMemberships() {
        long annaId = createUser("anna", identityProviderId);
        long bertId = createUser("bert", identityProviderId);

        ScimGroupUpdate scimGroupUpdate = create(identityProviderId, "Finance", toMemberIds(annaId, bertId));

        ScimGroup scimGroup = scimGroupUpdate.scimGroup();

        jdbcTemplate.update("UPDATE \"user\" SET activated = false WHERE id = ?", bertId);
        jdbcTemplate.update("DELETE FROM \"user\" WHERE id = ?", annaId);

        assertThat(getMemberIds(scimGroup.getId())).containsExactly(bertId);

        jdbcTemplate.update("DELETE FROM identity_provider WHERE id = ?", identityProviderId);

        assertThat(scimGroupService.fetchGroup(identityProviderId, scimGroup.getId())).isEmpty();
        assertThat(jdbcTemplate.queryForList("SELECT user_id FROM scim_group_member", Long.class)).isEmpty();
    }

    private ScimGroupUpdate create(
        long groupIdentityProviderId, String displayName, Set<String> memberIds, String... otherMemberIds) {

        Set<String> allMemberIds = new HashSet<>(memberIds);

        allMemberIds.addAll(List.of(otherMemberIds));

        return scimGroupService.create(
            groupIdentityProviderId, new ScimGroupContent(displayName, "external-" + displayName, allMemberIds));
    }

    private ScimGroup createGroup(long groupIdentityProviderId, String displayName) {
        ScimGroupUpdate scimGroupUpdate = create(groupIdentityProviderId, displayName, Set.of());

        return scimGroupUpdate.scimGroup();
    }

    private long createIdentityProvider(String name) {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "INSERT INTO identity_provider (name, issuer_uri, client_id, client_secret) " +
                    "VALUES (?, 'https://idp.example.com', 'client', 'secret') RETURNING id",
                Long.class, name));
    }

    private long createUser(String name, Long userIdentityProviderId) {
        String email = name + "@example.com";

        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "INSERT INTO \"user\" (login, email, activated, password_hash, identity_provider_id, " +
                    "scim_user_name, scim_user_name_key, created_by, last_modified_by, created_date, " +
                    "last_modified_date, version, uuid) " +
                    "VALUES (?, ?, true, 'hash', ?, ?, ?, 'system', 'system', now(), now(), 0, gen_random_uuid()) " +
                    "RETURNING id",
                Long.class, "scim-group-" + name, email, userIdentityProviderId, email, email));
    }

    private List<Long> createUsers(String name, int count) {
        return LongStream.range(0, count)
            .mapToObj(index -> createUser(name + index, identityProviderId))
            .toList();
    }

    private ScimGroup fetchGroup(long id) {
        Optional<ScimGroup> scimGroupOptional = scimGroupService.fetchGroup(identityProviderId, id);

        return scimGroupOptional.orElseThrow();
    }

    private List<Long> getMemberIds(long id) {
        return scimGroupService.getMembers(identityProviderId, List.of(id))
            .stream()
            .map(ScimGroupMember::userId)
            .toList();
    }

    private ScimGroup rename(ScimGroup scimGroup, String displayName) {
        return scimGroupService.update(
            identityProviderId, scimGroup.getId(),
            scimGroupContent -> new ScimGroupContent(
                displayName, scimGroupContent.externalId(), scimGroupContent.memberIds()))
            .map(ScimGroupUpdate::scimGroup)
            .orElseThrow();
    }

    private ScimGroupUpdate replaceMembers(ScimGroup scimGroup, Set<String> memberIds) {
        return scimGroupService.update(
            identityProviderId, scimGroup.getId(),
            scimGroupContent -> new ScimGroupContent(
                scimGroupContent.displayName(), scimGroupContent.externalId(), memberIds))
            .orElseThrow();
    }

    private static Set<String> toMemberIds(Long... userIds) {
        return List.of(userIds)
            .stream()
            .map(String::valueOf)
            .collect(Collectors.toSet());
    }
}
