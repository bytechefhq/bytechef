package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.HashMap;
import java.util.Map;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * What fills each need, by key: the id of a data table, a connection, a project deployment that serves a needed workflow, an API collection, or a project deployment that runs a needed agent of another project. An agent of the app&#39;s own project takes no id.
 */

@Schema(name = "AppNeedChoices", description = "What fills each need, by key: the id of a data table, a connection, a project deployment that serves a needed workflow, an API collection, or a project deployment that runs a needed agent of another project. An agent of the app's own project takes no id.")
@JsonTypeName("AppNeedChoices")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppNeedChoicesModel {

  private Map<String, Long> tables = new HashMap<>();

  private Map<String, Long> connections = new HashMap<>();

  private Map<String, Long> projectDeployments = new HashMap<>();

  private Map<String, Long> apiCollections = new HashMap<>();

  private Map<String, Long> agentProjectDeploymentIds = new HashMap<>();

  public AppNeedChoicesModel tables(Map<String, Long> tables) {
    this.tables = tables;
    return this;
  }

  public AppNeedChoicesModel putTablesItem(String key, Long tablesItem) {
    if (this.tables == null) {
      this.tables = new HashMap<>();
    }
    this.tables.put(key, tablesItem);
    return this;
  }

  /**
   * Get tables
   * @return tables
   */
  
  @Schema(name = "tables", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("tables")
  public Map<String, Long> getTables() {
    return tables;
  }

  @JsonProperty("tables")
  public void setTables(Map<String, Long> tables) {
    this.tables = tables;
  }

  public AppNeedChoicesModel connections(Map<String, Long> connections) {
    this.connections = connections;
    return this;
  }

  public AppNeedChoicesModel putConnectionsItem(String key, Long connectionsItem) {
    if (this.connections == null) {
      this.connections = new HashMap<>();
    }
    this.connections.put(key, connectionsItem);
    return this;
  }

  /**
   * Get connections
   * @return connections
   */
  
  @Schema(name = "connections", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("connections")
  public Map<String, Long> getConnections() {
    return connections;
  }

  @JsonProperty("connections")
  public void setConnections(Map<String, Long> connections) {
    this.connections = connections;
  }

  public AppNeedChoicesModel projectDeployments(Map<String, Long> projectDeployments) {
    this.projectDeployments = projectDeployments;
    return this;
  }

  public AppNeedChoicesModel putProjectDeploymentsItem(String key, Long projectDeploymentsItem) {
    if (this.projectDeployments == null) {
      this.projectDeployments = new HashMap<>();
    }
    this.projectDeployments.put(key, projectDeploymentsItem);
    return this;
  }

  /**
   * Get projectDeployments
   * @return projectDeployments
   */
  
  @Schema(name = "projectDeployments", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectDeployments")
  public Map<String, Long> getProjectDeployments() {
    return projectDeployments;
  }

  @JsonProperty("projectDeployments")
  public void setProjectDeployments(Map<String, Long> projectDeployments) {
    this.projectDeployments = projectDeployments;
  }

  public AppNeedChoicesModel apiCollections(Map<String, Long> apiCollections) {
    this.apiCollections = apiCollections;
    return this;
  }

  public AppNeedChoicesModel putApiCollectionsItem(String key, Long apiCollectionsItem) {
    if (this.apiCollections == null) {
      this.apiCollections = new HashMap<>();
    }
    this.apiCollections.put(key, apiCollectionsItem);
    return this;
  }

  /**
   * Get apiCollections
   * @return apiCollections
   */
  
  @Schema(name = "apiCollections", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("apiCollections")
  public Map<String, Long> getApiCollections() {
    return apiCollections;
  }

  @JsonProperty("apiCollections")
  public void setApiCollections(Map<String, Long> apiCollections) {
    this.apiCollections = apiCollections;
  }

  public AppNeedChoicesModel agentProjectDeploymentIds(Map<String, Long> agentProjectDeploymentIds) {
    this.agentProjectDeploymentIds = agentProjectDeploymentIds;
    return this;
  }

  public AppNeedChoicesModel putAgentProjectDeploymentIdsItem(String key, Long agentProjectDeploymentIdsItem) {
    if (this.agentProjectDeploymentIds == null) {
      this.agentProjectDeploymentIds = new HashMap<>();
    }
    this.agentProjectDeploymentIds.put(key, agentProjectDeploymentIdsItem);
    return this;
  }

  /**
   * Get agentProjectDeploymentIds
   * @return agentProjectDeploymentIds
   */
  
  @Schema(name = "agentProjectDeploymentIds", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("agentProjectDeploymentIds")
  public Map<String, Long> getAgentProjectDeploymentIds() {
    return agentProjectDeploymentIds;
  }

  @JsonProperty("agentProjectDeploymentIds")
  public void setAgentProjectDeploymentIds(Map<String, Long> agentProjectDeploymentIds) {
    this.agentProjectDeploymentIds = agentProjectDeploymentIds;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppNeedChoicesModel appNeedChoices = (AppNeedChoicesModel) o;
    return Objects.equals(this.tables, appNeedChoices.tables) &&
        Objects.equals(this.connections, appNeedChoices.connections) &&
        Objects.equals(this.projectDeployments, appNeedChoices.projectDeployments) &&
        Objects.equals(this.apiCollections, appNeedChoices.apiCollections) &&
        Objects.equals(this.agentProjectDeploymentIds, appNeedChoices.agentProjectDeploymentIds);
  }

  @Override
  public int hashCode() {
    return Objects.hash(tables, connections, projectDeployments, apiCollections, agentProjectDeploymentIds);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppNeedChoicesModel {\n");
    sb.append("    tables: ").append(toIndentedString(tables)).append("\n");
    sb.append("    connections: ").append(toIndentedString(connections)).append("\n");
    sb.append("    projectDeployments: ").append(toIndentedString(projectDeployments)).append("\n");
    sb.append("    apiCollections: ").append(toIndentedString(apiCollections)).append("\n");
    sb.append("    agentProjectDeploymentIds: ").append(toIndentedString(agentProjectDeploymentIds)).append("\n");
    sb.append("}");
    return sb.toString();
  }

  /**
   * Convert the given object to string with each line indented by 4 spaces
   * (except the first line).
   */
  private String toIndentedString(@Nullable Object o) {
    return o == null ? "null" : o.toString().replace("\n", "\n    ");
  }
}

