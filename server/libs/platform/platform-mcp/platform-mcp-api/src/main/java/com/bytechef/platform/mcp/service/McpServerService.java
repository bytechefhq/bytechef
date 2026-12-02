/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.mcp.service;

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Service interface for managing MCP servers within the system. Provides methods to create, update, delete, and query
 * MCP servers.
 */
public interface McpServerService {

    /**
     * Creates a new MCP server.
     *
     * @param mcpServer the MCP server to create
     * @return the created MCP server
     */
    McpServer create(McpServer mcpServer);

    /**
     * Creates a new MCP server from the provided input parameters.
     *
     * @param name        the name of the server
     * @param type        the type of the server
     * @param environment the environment of the server
     * @param enabled     whether the server is enabled (can be null for default value)
     * @return the created MCP server
     */
    McpServer create(String name, PlatformType type, Environment environment, Boolean enabled);

    /**
     * Deletes an MCP server by ID.
     *
     * @param mcpServerId the ID of the MCP server to delete
     */
    void delete(long mcpServerId);

    /**
     * Reports whether an MCP server named {@code name} already exists in {@code environment}.
     *
     * @param name        the server name
     * @param environment the environment
     * @param excludeUuid a lineage identifier whose servers are ignored, or {@code null}
     * @return {@code true} when a server of that name exists in that environment
     */
    boolean existsByNameAndEnvironment(String name, Environment environment, @Nullable UUID excludeUuid);

    /**
     * Retrieves an MCP server by its unique identifier.
     *
     * @param mcpServerId the unique identifier of the MCP server to retrieve
     * @return the MCP server with the specified ID
     */
    McpServer getMcpServer(long mcpServerId);

    String getMcpServerSecretKey(long mcpServerId);

    String getEditableMcpServerSecretKey(long mcpServerId);

    /**
     * Fetches an MCP server by its id without a permission check, for the ownership and environment resolvers that the
     * gated {@link #getMcpServer(long)} consults.
     *
     * @param mcpServerId the unique identifier of the MCP server
     * @return the MCP server, or empty when none exists
     */
    Optional<McpServer> fetchMcpServer(long mcpServerId);

    Optional<McpServer> fetchMcpServer(String secretKey);

    Optional<Long> fetchMcpServerEnvironmentId(long mcpServerId);

    /**
     * Retrieves an MCP server by its secret key.
     *
     * @param secretKey the secret key used to identify the MCP server
     * @return the MCP server associated with the specified secret key
     */
    McpServer getMcpServer(String secretKey);

    /**
     * Retrieves an MCP server by its cross-environment lineage identifier and environment.
     *
     * @param uuid        the lineage identifier
     * @param environment the environment
     * @return the MCP server, if one exists
     */
    Optional<McpServer> fetchMcpServer(UUID uuid, Environment environment);

    /**
     * Gets the enabled MCP servers of the given platform type; ungated, meant for internal callers that already
     * authenticated the caller.
     *
     * @param type the type to filter by
     * @return a list of the enabled MCP servers with the given type
     */
    List<McpServer> getEnabledMcpServers(PlatformType type);

    /**
     * Gets MCP servers filtered by type.
     *
     * @param type the type to filter by
     * @return a list of MCP servers with the given type
     */
    List<McpServer> getMcpServers(PlatformType type);

    McpServer rotateSecretKey(long mcpServerId);

    /**
     * Updates an existing MCP server.
     *
     * @param mcpServer the MCP server to update
     * @return the updated MCP server
     */
    McpServer update(McpServer mcpServer);

    /**
     * Updates an existing MCP server with the provided input parameters.
     *
     * @param id      the ID of the MCP server to update
     * @param name    the name of the server (can be null if not updating)
     * @param enabled whether the server is enabled (can be null if not updating)
     * @return the updated MCP server
     * @throws IllegalArgumentException if the MCP server with the given ID is not found
     */
    McpServer update(long id, String name, Boolean enabled);

    /**
     * Updates an existing MCP server's name, enabled state and authorization flags in a single operation. A rejected
     * combination leaves the server unchanged.
     *
     * @param id                       the ID of the MCP server to update
     * @param name                     the name of the server (can be null if not updating)
     * @param enabled                  whether the server is enabled (can be null if not updating)
     * @param enforceToolAuthorization whether tool authorization is enforced (can be null if not updating)
     * @param authenticationRequired   whether authentication is required (can be null if not updating)
     * @return the updated MCP server
     * @throws IllegalArgumentException if the MCP server is not found or the flag combination is invalid
     */
    McpServer update(
        long id, String name, Boolean enabled, Boolean enforceToolAuthorization, Boolean authenticationRequired);

    /**
     * Updates the tags of an MCP server.
     *
     * @param id     the ID of the MCP server to update
     * @param tagIds the list of tag IDs to set
     * @return the updated MCP server
     * @throws IllegalArgumentException if the MCP server with the given ID is not found
     */
    McpServer updateTags(long id, List<Long> tagIds);
}
