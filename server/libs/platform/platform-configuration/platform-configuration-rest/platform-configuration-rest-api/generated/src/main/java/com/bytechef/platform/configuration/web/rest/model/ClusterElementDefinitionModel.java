package com.bytechef.platform.configuration.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.platform.configuration.web.rest.model.HelpModel;
import com.bytechef.platform.configuration.web.rest.model.PropertyModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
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
 * A cluster element definition.
 */

@Schema(name = "ClusterElementDefinition", description = "A cluster element definition.")
@JsonTypeName("ClusterElementDefinition")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-11-28T16:22:22.598333+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ClusterElementDefinitionModel {

  private String componentName;

  private Integer componentVersion;

  private @Nullable String description;

  private @Nullable HelpModel help;

  private String name;

  private @Nullable String icon;

  private Boolean outputDefined;

  private @Nullable Boolean outputFunctionDefined;

  private @Nullable Boolean outputSchemaDefined;

  /**
   * How much damage one call of this tool can do.
   */
  public enum RiskLevelEnum {
    LOW("LOW"),
    
    MEDIUM("MEDIUM"),
    
    HIGH("HIGH"),
    
    CRITICAL("CRITICAL");

    private final String value;

    RiskLevelEnum(String value) {
      this.value = value;
    }

    @JsonValue
    public String getValue() {
      return value;
    }

    @Override
    public String toString() {
      return String.valueOf(value);
    }

    @JsonCreator
    public static RiskLevelEnum fromValue(String value) {
      for (RiskLevelEnum b : RiskLevelEnum.values()) {
        if (b.value.equals(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private @Nullable RiskLevelEnum riskLevel;

  private @Nullable String title;

  private @Nullable Boolean toolsProvider;

  private String type;

  private List<@Valid PropertyModel> properties = new ArrayList<>();

  private @Nullable Boolean testable;

  public ClusterElementDefinitionModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ClusterElementDefinitionModel(String componentName, Integer componentVersion, String name, Boolean outputDefined, String type) {
    this.componentName = componentName;
    this.componentVersion = componentVersion;
    this.name = name;
    this.outputDefined = outputDefined;
    this.type = type;
  }

  public ClusterElementDefinitionModel componentName(String componentName) {
    this.componentName = componentName;
    return this;
  }

  /**
   * The component name.
   * @return componentName
   */
  @NotNull 
  @Schema(name = "componentName", description = "The component name.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("componentName")
  public String getComponentName() {
    return componentName;
  }

  @JsonProperty("componentName")
  public void setComponentName(String componentName) {
    this.componentName = componentName;
  }

  public ClusterElementDefinitionModel componentVersion(Integer componentVersion) {
    this.componentVersion = componentVersion;
    return this;
  }

  /**
   * The component version.
   * @return componentVersion
   */
  @NotNull 
  @Schema(name = "componentVersion", description = "The component version.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("componentVersion")
  public Integer getComponentVersion() {
    return componentVersion;
  }

  @JsonProperty("componentVersion")
  public void setComponentVersion(Integer componentVersion) {
    this.componentVersion = componentVersion;
  }

  public ClusterElementDefinitionModel description(@Nullable String description) {
    this.description = description;
    return this;
  }

  /**
   * The cluster element description.
   * @return description
   */
  
  @Schema(name = "description", description = "The cluster element description.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("description")
  public @Nullable String getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(@Nullable String description) {
    this.description = description;
  }

  public ClusterElementDefinitionModel help(@Nullable HelpModel help) {
    this.help = help;
    return this;
  }

  /**
   * Get help
   * @return help
   */
  @Valid 
  @Schema(name = "help", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("help")
  public @Nullable HelpModel getHelp() {
    return help;
  }

  @JsonProperty("help")
  public void setHelp(@Nullable HelpModel help) {
    this.help = help;
  }

  public ClusterElementDefinitionModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * The cluster element name.
   * @return name
   */
  @NotNull 
  @Schema(name = "name", description = "The cluster element name.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public ClusterElementDefinitionModel icon(@Nullable String icon) {
    this.icon = icon;
    return this;
  }

  /**
   * The component icon.
   * @return icon
   */
  
  @Schema(name = "icon", description = "The component icon.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("icon")
  public @Nullable String getIcon() {
    return icon;
  }

  @JsonProperty("icon")
  public void setIcon(@Nullable String icon) {
    this.icon = icon;
  }

  public ClusterElementDefinitionModel outputDefined(Boolean outputDefined) {
    this.outputDefined = outputDefined;
    return this;
  }

  /**
   * Does action defines output.
   * @return outputDefined
   */
  @NotNull 
  @Schema(name = "outputDefined", description = "Does action defines output.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("outputDefined")
  public Boolean getOutputDefined() {
    return outputDefined;
  }

  @JsonProperty("outputDefined")
  public void setOutputDefined(Boolean outputDefined) {
    this.outputDefined = outputDefined;
  }

  public ClusterElementDefinitionModel outputFunctionDefined(@Nullable Boolean outputFunctionDefined) {
    this.outputFunctionDefined = outputFunctionDefined;
    return this;
  }

  /**
   * Does action defines output function.
   * @return outputFunctionDefined
   */
  
  @Schema(name = "outputFunctionDefined", description = "Does action defines output function.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("outputFunctionDefined")
  public @Nullable Boolean getOutputFunctionDefined() {
    return outputFunctionDefined;
  }

  @JsonProperty("outputFunctionDefined")
  public void setOutputFunctionDefined(@Nullable Boolean outputFunctionDefined) {
    this.outputFunctionDefined = outputFunctionDefined;
  }

  public ClusterElementDefinitionModel outputSchemaDefined(@Nullable Boolean outputSchemaDefined) {
    this.outputSchemaDefined = outputSchemaDefined;
    return this;
  }

  /**
   * Does action defines output schema.
   * @return outputSchemaDefined
   */
  
  @Schema(name = "outputSchemaDefined", description = "Does action defines output schema.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("outputSchemaDefined")
  public @Nullable Boolean getOutputSchemaDefined() {
    return outputSchemaDefined;
  }

  @JsonProperty("outputSchemaDefined")
  public void setOutputSchemaDefined(@Nullable Boolean outputSchemaDefined) {
    this.outputSchemaDefined = outputSchemaDefined;
  }

  public ClusterElementDefinitionModel riskLevel(@Nullable RiskLevelEnum riskLevel) {
    this.riskLevel = riskLevel;
    return this;
  }

  /**
   * How much damage one call of this tool can do.
   * @return riskLevel
   */
  
  @Schema(name = "riskLevel", description = "How much damage one call of this tool can do.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("riskLevel")
  public @Nullable RiskLevelEnum getRiskLevel() {
    return riskLevel;
  }

  @JsonProperty("riskLevel")
  public void setRiskLevel(@Nullable RiskLevelEnum riskLevel) {
    this.riskLevel = riskLevel;
  }

  public ClusterElementDefinitionModel title(@Nullable String title) {
    this.title = title;
    return this;
  }

  /**
   * The cluster element title.
   * @return title
   */
  
  @Schema(name = "title", description = "The cluster element title.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("title")
  public @Nullable String getTitle() {
    return title;
  }

  @JsonProperty("title")
  public void setTitle(@Nullable String title) {
    this.title = title;
  }

  public ClusterElementDefinitionModel toolsProvider(@Nullable Boolean toolsProvider) {
    this.toolsProvider = toolsProvider;
    return this;
  }

  /**
   * Does the cluster element return a set of tools instead of performing one action.
   * @return toolsProvider
   */
  
  @Schema(name = "toolsProvider", description = "Does the cluster element return a set of tools instead of performing one action.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("toolsProvider")
  public @Nullable Boolean getToolsProvider() {
    return toolsProvider;
  }

  @JsonProperty("toolsProvider")
  public void setToolsProvider(@Nullable Boolean toolsProvider) {
    this.toolsProvider = toolsProvider;
  }

  public ClusterElementDefinitionModel type(String type) {
    this.type = type;
    return this;
  }

  /**
   * The cluster element type.
   * @return type
   */
  @NotNull 
  @Schema(name = "type", description = "The cluster element type.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("type")
  public String getType() {
    return type;
  }

  @JsonProperty("type")
  public void setType(String type) {
    this.type = type;
  }

  public ClusterElementDefinitionModel properties(List<@Valid PropertyModel> properties) {
    this.properties = properties;
    return this;
  }

  public ClusterElementDefinitionModel addPropertiesItem(PropertyModel propertiesItem) {
    if (this.properties == null) {
      this.properties = new ArrayList<>();
    }
    this.properties.add(propertiesItem);
    return this;
  }

  /**
   * The list of action properties.
   * @return properties
   */
  
  @Schema(name = "properties", description = "The list of action properties.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("properties")
  public List<@Valid PropertyModel> getProperties() {
    return properties;
  }

  @JsonProperty("properties")
  public void setProperties(List<@Valid PropertyModel> properties) {
    this.properties = properties;
  }

  public ClusterElementDefinitionModel testable(@Nullable Boolean testable) {
    this.testable = testable;
    return this;
  }

  /**
   * Can the cluster element be run on its own to test it.
   * @return testable
   */
  
  @Schema(name = "testable", description = "Can the cluster element be run on its own to test it.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("testable")
  public @Nullable Boolean getTestable() {
    return testable;
  }

  @JsonProperty("testable")
  public void setTestable(@Nullable Boolean testable) {
    this.testable = testable;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ClusterElementDefinitionModel clusterElementDefinition = (ClusterElementDefinitionModel) o;
    return Objects.equals(this.componentName, clusterElementDefinition.componentName) &&
        Objects.equals(this.componentVersion, clusterElementDefinition.componentVersion) &&
        Objects.equals(this.description, clusterElementDefinition.description) &&
        Objects.equals(this.help, clusterElementDefinition.help) &&
        Objects.equals(this.name, clusterElementDefinition.name) &&
        Objects.equals(this.icon, clusterElementDefinition.icon) &&
        Objects.equals(this.outputDefined, clusterElementDefinition.outputDefined) &&
        Objects.equals(this.outputFunctionDefined, clusterElementDefinition.outputFunctionDefined) &&
        Objects.equals(this.outputSchemaDefined, clusterElementDefinition.outputSchemaDefined) &&
        Objects.equals(this.riskLevel, clusterElementDefinition.riskLevel) &&
        Objects.equals(this.title, clusterElementDefinition.title) &&
        Objects.equals(this.toolsProvider, clusterElementDefinition.toolsProvider) &&
        Objects.equals(this.type, clusterElementDefinition.type) &&
        Objects.equals(this.properties, clusterElementDefinition.properties) &&
        Objects.equals(this.testable, clusterElementDefinition.testable);
  }

  @Override
  public int hashCode() {
    return Objects.hash(componentName, componentVersion, description, help, name, icon, outputDefined, outputFunctionDefined, outputSchemaDefined, riskLevel, title, toolsProvider, type, properties, testable);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ClusterElementDefinitionModel {\n");
    sb.append("    componentName: ").append(toIndentedString(componentName)).append("\n");
    sb.append("    componentVersion: ").append(toIndentedString(componentVersion)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    help: ").append(toIndentedString(help)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    icon: ").append(toIndentedString(icon)).append("\n");
    sb.append("    outputDefined: ").append(toIndentedString(outputDefined)).append("\n");
    sb.append("    outputFunctionDefined: ").append(toIndentedString(outputFunctionDefined)).append("\n");
    sb.append("    outputSchemaDefined: ").append(toIndentedString(outputSchemaDefined)).append("\n");
    sb.append("    riskLevel: ").append(toIndentedString(riskLevel)).append("\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    toolsProvider: ").append(toIndentedString(toolsProvider)).append("\n");
    sb.append("    type: ").append(toIndentedString(type)).append("\n");
    sb.append("    properties: ").append(toIndentedString(properties)).append("\n");
    sb.append("    testable: ").append(toIndentedString(testable)).append("\n");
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

