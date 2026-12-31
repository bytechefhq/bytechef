/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.repository;

import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.domain.ScimGroupMember;
import com.bytechef.ee.platform.user.domain.ScimGroupSummary;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ScimGroupRepository extends Repository<ScimGroup, Long> {

    long countByIdentityProviderId(long identityProviderId);

    @Modifying
    @Query("DELETE FROM scim_group WHERE identity_provider_id = :identityProviderId AND id = :id")
    int deleteByIdentityProviderIdAndId(
        @Param("identityProviderId") long identityProviderId, @Param("id") long id);

    @Modifying
    @Query("DELETE FROM scim_group_member WHERE scim_group_id = :id AND user_id IN (:userIds)")
    int deleteMembers(@Param("id") long id, @Param("userIds") Collection<Long> userIds);

    Page<ScimGroup> findAllByIdentityProviderId(long identityProviderId, Pageable pageable);

    List<ScimGroup> findAllByIdentityProviderIdAndExternalIdOrderById(long identityProviderId, String externalId);

    @Query("""
        SELECT scim_group_member.scim_group_id, scim_group_member.user_id, "user".scim_user_name AS user_name
        FROM scim_group_member
        JOIN scim_group ON scim_group.id = scim_group_member.scim_group_id
        JOIN "user" ON "user".id = scim_group_member.user_id
        WHERE scim_group.identity_provider_id = :identityProviderId AND scim_group.id IN (:ids)
        ORDER BY scim_group_member.scim_group_id, scim_group_member.user_id
        """)
    List<ScimGroupMember> findAllMembers(
        @Param("identityProviderId") long identityProviderId, @Param("ids") Collection<Long> ids);

    @Query("""
        SELECT scim_group.id, scim_group.display_name, COUNT(scim_group_member.user_id) AS member_count
        FROM scim_group
        LEFT JOIN scim_group_member ON scim_group_member.scim_group_id = scim_group.id
        WHERE scim_group.identity_provider_id = :identityProviderId
        GROUP BY scim_group.id, scim_group.display_name, scim_group.display_name_key
        ORDER BY scim_group.display_name_key
        """)
    List<ScimGroupSummary> findAllSummaries(@Param("identityProviderId") long identityProviderId);

    Optional<ScimGroup> findByIdentityProviderIdAndDisplayNameKey(long identityProviderId, String displayNameKey);

    Optional<ScimGroup> findByIdentityProviderIdAndId(long identityProviderId, long id);

    @Query("SELECT * FROM scim_group WHERE identity_provider_id = :identityProviderId AND id = :id FOR UPDATE")
    Optional<ScimGroup> findByIdentityProviderIdAndIdForUpdate(
        @Param("identityProviderId") long identityProviderId, @Param("id") long id);

    @Query("SELECT user_id FROM scim_group_member WHERE scim_group_id = :id")
    List<Long> findMemberUserIds(@Param("id") long id);

    @Modifying
    @Query("""
        INSERT INTO scim_group_member (scim_group_id, user_id)
        SELECT :id, "user".id
        FROM "user"
        WHERE "user".identity_provider_id = :identityProviderId AND "user".id IN (:userIds)
        """)
    int insertMembers(
        @Param("identityProviderId") long identityProviderId, @Param("id") long id,
        @Param("userIds") Collection<Long> userIds);

    ScimGroup save(ScimGroup scimGroup);
}
