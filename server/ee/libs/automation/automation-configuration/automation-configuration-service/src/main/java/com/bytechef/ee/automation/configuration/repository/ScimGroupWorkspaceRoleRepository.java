/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.repository;

import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
@ConditionalOnEEVersion
public interface ScimGroupWorkspaceRoleRepository extends ListCrudRepository<ScimGroupWorkspaceRole, Long> {

    long countByCustomRoleId(long customRoleId);

    @Query("""
        SELECT COUNT(*) FROM scim_group
        WHERE scim_group.identity_provider_id = :identityProviderId AND scim_group.id IN (:scimGroupIds)
        """)
    long countScimGroups(
        @Param("identityProviderId") long identityProviderId, @Param("scimGroupIds") Collection<Long> scimGroupIds);

    boolean existsByWorkspaceId(long workspaceId);

    List<ScimGroupWorkspaceRole> findAllByIdentityProviderIdOrderByPosition(long identityProviderId);

    List<ScimGroupWorkspaceRole> findAllByWorkspaceIdOrderByPositionAscIdAsc(long workspaceId);

    @Query("""
        SELECT scim_group_workspace_role.id AS scim_group_workspace_role_id, scim_group_member.user_id AS user_id
        FROM scim_group_workspace_role
        JOIN scim_group_member ON scim_group_member.scim_group_id = scim_group_workspace_role.scim_group_id
        WHERE scim_group_workspace_role.workspace_id = :workspaceId
        ORDER BY scim_group_workspace_role.position, scim_group_workspace_role.id, scim_group_member.user_id
        """)
    List<ScimGroupWorkspaceRoleMember> findAllMembers(@Param("workspaceId") long workspaceId);

    @Query("""
        SELECT scim_group_workspace_role.id AS scim_group_workspace_role_id, scim_group.display_name AS scim_group_name
        FROM scim_group_workspace_role
        JOIN scim_group ON scim_group.id = scim_group_workspace_role.scim_group_id
        WHERE scim_group_workspace_role.workspace_id = :workspaceId
        """)
    List<ScimGroupWorkspaceRoleName> findAllNames(@Param("workspaceId") long workspaceId);

    @Query("""
        SELECT scim_group_workspace_role.* FROM scim_group_workspace_role
        JOIN scim_group_member ON scim_group_member.scim_group_id = scim_group_workspace_role.scim_group_id
        WHERE scim_group_workspace_role.workspace_id = :workspaceId AND scim_group_member.user_id = :userId
        ORDER BY scim_group_workspace_role.position, scim_group_workspace_role.id
        LIMIT 1
        """)
    Optional<ScimGroupWorkspaceRole> findWinningLink(
        @Param("workspaceId") long workspaceId, @Param("userId") long userId);

    @Query("SELECT DISTINCT workspace_id FROM scim_group_workspace_role ORDER BY workspace_id")
    List<Long> findWorkspaceIds();

    @Query("""
        SELECT DISTINCT workspace_id FROM scim_group_workspace_role
        WHERE identity_provider_id = :identityProviderId ORDER BY workspace_id
        """)
    List<Long> findWorkspaceIdsByIdentityProviderId(@Param("identityProviderId") long identityProviderId);
}
