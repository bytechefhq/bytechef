/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.repository;

import com.bytechef.ee.automation.ai.mcp.role.domain.McpComponentRole;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Modifying;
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
public interface McpComponentRoleRepository extends ListCrudRepository<McpComponentRole, Long> {

    long countByCustomRoleId(long customRoleId);

    @Modifying
    @Query("DELETE FROM mcp_component_role WHERE mcp_component_id = :mcpComponentId")
    void deleteAllByMcpComponentId(@Param("mcpComponentId") long mcpComponentId);

    List<McpComponentRole> findAllByMcpComponentIdInOrderById(Collection<Long> mcpComponentIds);

    @Query("SELECT id FROM mcp_component WHERE id = :mcpComponentId FOR UPDATE")
    Optional<Long> lockMcpComponent(@Param("mcpComponentId") long mcpComponentId);
}
