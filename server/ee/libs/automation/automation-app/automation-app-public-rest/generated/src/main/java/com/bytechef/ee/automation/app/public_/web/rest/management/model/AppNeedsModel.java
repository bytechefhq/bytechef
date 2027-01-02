package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppApiCollectionNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppConnectionNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppTableNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppWorkflowNeedModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.lang.Nullable;
import java.util.NoSuchElementException;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * What an app needs, each need under the key the app&#39;s code uses.
 */

@Schema(name = "AppNeeds", description = "What an app needs, each need under the key the app's code uses.")
@JsonTypeName("AppNeeds")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppNeedsModel {

  private Map<String, @Valid AppWorkflowNeedModel> workflows = new HashMap<>();

  private Map<String, @Valid AppTableNeedModel> tables = new HashMap<>();

  private Map<String, @Valid AppConnectionNeedModel> connections = new HashMap<>();

  private Map<String, @Valid AppApiCollectionNeedModel> apiCollections = new HashMap<>();

  private JsonNullable<Map<String, @Valid AppAgentNeedModel>> agents = JsonNullable.<Map<String, @Valid AppAgentNeedModel>>undefined();

  public AppNeedsModel workflows(Map<String, @Valid AppWorkflowNeedModel> workflows) {
    this.workflows = workflows;
    return this;
  }

  public AppNeedsModel putWorkflowsItem(String key, AppWorkflowNeedModel workflowsItem) {
    if (this.workflows == null) {
      this.workflows = new HashMap<>();
    }
    this.workflows.put(key, workflowsItem);
    return this;
  }

  /**
   * Get workflows
   * @return workflows
   */
  
  @Schema(name = "workflows", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflows")
  public Map<String, @Valid AppWorkflowNeedModel> getWorkflows() {
    return workflows;
  }

  @JsonProperty("workflows")
  public void setWorkflows(Map<String, @Valid AppWorkflowNeedModel> workflows) {
    this.workflows = workflows;
  }

  public AppNeedsModel tables(Map<String, @Valid AppTableNeedModel> tables) {
    this.tables = tables;
    return this;
  }

  public AppNeedsModel putTablesItem(String key, AppTableNeedModel tablesItem) {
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
  public Map<String, @Valid AppTableNeedModel> getTables() {
    return tables;
  }

  @JsonProperty("tables")
  public void setTables(Map<String, @Valid AppTableNeedModel> tables) {
    this.tables = tables;
  }

  public AppNeedsModel connections(Map<String, @Valid AppConnectionNeedModel> connections) {
    this.connections = connections;
    return this;
  }

  public AppNeedsModel putConnectionsItem(String key, AppConnectionNeedModel connectionsItem) {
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
  public Map<String, @Valid AppConnectionNeedModel> getConnections() {
    return connections;
  }

  @JsonProperty("connections")
  public void setConnections(Map<String, @Valid AppConnectionNeedModel> connections) {
    this.connections = connections;
  }

  public AppNeedsModel apiCollections(Map<String, @Valid AppApiCollectionNeedModel> apiCollections) {
    this.apiCollections = apiCollections;
    return this;
  }

  public AppNeedsModel putApiCollectionsItem(String key, AppApiCollectionNeedModel apiCollectionsItem) {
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
  public Map<String, @Valid AppApiCollectionNeedModel> getApiCollections() {
    return apiCollections;
  }

  @JsonProperty("apiCollections")
  public void setApiCollections(Map<String, @Valid AppApiCollectionNeedModel> apiCollections) {
    this.apiCollections = apiCollections;
  }

  public AppNeedsModel agents(Map<String, @Valid AppAgentNeedModel> agents) {
    this.agents = JsonNullable.of(agents);
    return this;
  }

  public AppNeedsModel putAgentsItem(String key, AppAgentNeedModel agentsItem) {
    if (this.agents == null || !this.agents.isPresent() || this.agents.get() == null) {
      this.agents = JsonNullable.of(new HashMap<>());
    }
    this.agents.get().put(key, agentsItem);
    return this;
  }

  /**
   * Absent or null keeps the app's agents. An empty object removes them.
   * @return agents
   */
  
  @Schema(name = "agents", description = "Absent or null keeps the app's agents. An empty object removes them.", requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true)
  @JsonProperty("agents")
  public JsonNullable<Map<String, @Valid AppAgentNeedModel>> getAgents() {
    return agents;
  }

  public void setAgents(JsonNullable<Map<String, @Valid AppAgentNeedModel>> agents) {
    this.agents = agents;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppNeedsModel appNeeds = (AppNeedsModel) o;
    return Objects.equals(this.workflows, appNeeds.workflows) &&
        Objects.equals(this.tables, appNeeds.tables) &&
        Objects.equals(this.connections, appNeeds.connections) &&
        Objects.equals(this.apiCollections, appNeeds.apiCollections) &&
        equalsNullable(this.agents, appNeeds.agents);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(workflows, tables, connections, apiCollections, hashCodeNullable(agents));
  }

  private static <T> int hashCodeNullable(JsonNullable<T> a) {
    if (a == null) {
      return 1;
    }
    return a.isPresent() ? Arrays.deepHashCode(new Object[]{a.get()}) : 31;
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppNeedsModel {\n");
    sb.append("    workflows: ").append(toIndentedString(workflows)).append("\n");
    sb.append("    tables: ").append(toIndentedString(tables)).append("\n");
    sb.append("    connections: ").append(toIndentedString(connections)).append("\n");
    sb.append("    apiCollections: ").append(toIndentedString(apiCollections)).append("\n");
    sb.append("    agents: ").append(toIndentedString(agents)).append("\n");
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

