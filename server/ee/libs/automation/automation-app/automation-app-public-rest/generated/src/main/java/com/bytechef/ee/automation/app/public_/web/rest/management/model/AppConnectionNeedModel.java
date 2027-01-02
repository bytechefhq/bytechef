package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * A connection the app uses, with the actions, tools and proxy methods it calls.
 */

@Schema(name = "AppConnectionNeed", description = "A connection the app uses, with the actions, tools and proxy methods it calls.")
@JsonTypeName("AppConnectionNeed")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:43:41.076771+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppConnectionNeedModel {

  private String componentName;

  private Integer connectionVersion;

  private List<String> actionNames = new ArrayList<>();

  private List<String> toolNames = new ArrayList<>();

  private @Nullable Boolean proxyEnabled;

  private List<String> proxyAllowedMethods = new ArrayList<>();

  public AppConnectionNeedModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppConnectionNeedModel(String componentName, Integer connectionVersion) {
    this.componentName = componentName;
    this.connectionVersion = connectionVersion;
  }

  public AppConnectionNeedModel componentName(String componentName) {
    this.componentName = componentName;
    return this;
  }

  /**
   * Get componentName
   * @return componentName
   */
  @NotNull 
  @Schema(name = "componentName", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("componentName")
  public String getComponentName() {
    return componentName;
  }

  @JsonProperty("componentName")
  public void setComponentName(String componentName) {
    this.componentName = componentName;
  }

  public AppConnectionNeedModel connectionVersion(Integer connectionVersion) {
    this.connectionVersion = connectionVersion;
    return this;
  }

  /**
   * Get connectionVersion
   * @return connectionVersion
   */
  @NotNull 
  @Schema(name = "connectionVersion", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("connectionVersion")
  public Integer getConnectionVersion() {
    return connectionVersion;
  }

  @JsonProperty("connectionVersion")
  public void setConnectionVersion(Integer connectionVersion) {
    this.connectionVersion = connectionVersion;
  }

  public AppConnectionNeedModel actionNames(List<String> actionNames) {
    this.actionNames = actionNames;
    return this;
  }

  public AppConnectionNeedModel addActionNamesItem(String actionNamesItem) {
    if (this.actionNames == null) {
      this.actionNames = new ArrayList<>();
    }
    this.actionNames.add(actionNamesItem);
    return this;
  }

  /**
   * Get actionNames
   * @return actionNames
   */
  
  @Schema(name = "actionNames", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("actionNames")
  public List<String> getActionNames() {
    return actionNames;
  }

  @JsonProperty("actionNames")
  public void setActionNames(List<String> actionNames) {
    this.actionNames = actionNames;
  }

  public AppConnectionNeedModel toolNames(List<String> toolNames) {
    this.toolNames = toolNames;
    return this;
  }

  public AppConnectionNeedModel addToolNamesItem(String toolNamesItem) {
    if (this.toolNames == null) {
      this.toolNames = new ArrayList<>();
    }
    this.toolNames.add(toolNamesItem);
    return this;
  }

  /**
   * Get toolNames
   * @return toolNames
   */
  
  @Schema(name = "toolNames", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("toolNames")
  public List<String> getToolNames() {
    return toolNames;
  }

  @JsonProperty("toolNames")
  public void setToolNames(List<String> toolNames) {
    this.toolNames = toolNames;
  }

  public AppConnectionNeedModel proxyEnabled(@Nullable Boolean proxyEnabled) {
    this.proxyEnabled = proxyEnabled;
    return this;
  }

  /**
   * Get proxyEnabled
   * @return proxyEnabled
   */
  
  @Schema(name = "proxyEnabled", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("proxyEnabled")
  public @Nullable Boolean getProxyEnabled() {
    return proxyEnabled;
  }

  @JsonProperty("proxyEnabled")
  public void setProxyEnabled(@Nullable Boolean proxyEnabled) {
    this.proxyEnabled = proxyEnabled;
  }

  public AppConnectionNeedModel proxyAllowedMethods(List<String> proxyAllowedMethods) {
    this.proxyAllowedMethods = proxyAllowedMethods;
    return this;
  }

  public AppConnectionNeedModel addProxyAllowedMethodsItem(String proxyAllowedMethodsItem) {
    if (this.proxyAllowedMethods == null) {
      this.proxyAllowedMethods = new ArrayList<>();
    }
    this.proxyAllowedMethods.add(proxyAllowedMethodsItem);
    return this;
  }

  /**
   * Get proxyAllowedMethods
   * @return proxyAllowedMethods
   */
  
  @Schema(name = "proxyAllowedMethods", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("proxyAllowedMethods")
  public List<String> getProxyAllowedMethods() {
    return proxyAllowedMethods;
  }

  @JsonProperty("proxyAllowedMethods")
  public void setProxyAllowedMethods(List<String> proxyAllowedMethods) {
    this.proxyAllowedMethods = proxyAllowedMethods;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppConnectionNeedModel appConnectionNeed = (AppConnectionNeedModel) o;
    return Objects.equals(this.componentName, appConnectionNeed.componentName) &&
        Objects.equals(this.connectionVersion, appConnectionNeed.connectionVersion) &&
        Objects.equals(this.actionNames, appConnectionNeed.actionNames) &&
        Objects.equals(this.toolNames, appConnectionNeed.toolNames) &&
        Objects.equals(this.proxyEnabled, appConnectionNeed.proxyEnabled) &&
        Objects.equals(this.proxyAllowedMethods, appConnectionNeed.proxyAllowedMethods);
  }

  @Override
  public int hashCode() {
    return Objects.hash(componentName, connectionVersion, actionNames, toolNames, proxyEnabled, proxyAllowedMethods);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppConnectionNeedModel {\n");
    sb.append("    componentName: ").append(toIndentedString(componentName)).append("\n");
    sb.append("    connectionVersion: ").append(toIndentedString(connectionVersion)).append("\n");
    sb.append("    actionNames: ").append(toIndentedString(actionNames)).append("\n");
    sb.append("    toolNames: ").append(toIndentedString(toolNames)).append("\n");
    sb.append("    proxyEnabled: ").append(toIndentedString(proxyEnabled)).append("\n");
    sb.append("    proxyAllowedMethods: ").append(toIndentedString(proxyAllowedMethods)).append("\n");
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

