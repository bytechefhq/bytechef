package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentSourceModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentStateModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentToolModel;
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
 * What an agent can do. Everyone who can open the app can use it through the agent.
 */

@Schema(name = "AppAgentAbilities", description = "What an agent can do. Everyone who can open the app can use it through the agent.")
@JsonTypeName("AppAgentAbilities")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppAgentAbilitiesModel {

  private @Nullable AppAgentStateModel state;

  private @Nullable AppAgentSourceModel source;

  private @Nullable String label;

  private @Nullable Boolean chatMemory;

  private @Nullable Boolean mayAskByItself;

  private @Nullable Boolean notesAndSkillChangesOff;

  private @Nullable Boolean rulesRead;

  private List<@Valid AppAgentToolModel> tools = new ArrayList<>();

  public AppAgentAbilitiesModel state(@Nullable AppAgentStateModel state) {
    this.state = state;
    return this;
  }

  /**
   * Get state
   * @return state
   */
  @Valid 
  @Schema(name = "state", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("state")
  public @Nullable AppAgentStateModel getState() {
    return state;
  }

  @JsonProperty("state")
  public void setState(@Nullable AppAgentStateModel state) {
    this.state = state;
  }

  public AppAgentAbilitiesModel source(@Nullable AppAgentSourceModel source) {
    this.source = source;
    return this;
  }

  /**
   * Get source
   * @return source
   */
  @Valid 
  @Schema(name = "source", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("source")
  public @Nullable AppAgentSourceModel getSource() {
    return source;
  }

  @JsonProperty("source")
  public void setSource(@Nullable AppAgentSourceModel source) {
    this.source = source;
  }

  public AppAgentAbilitiesModel label(@Nullable String label) {
    this.label = label;
    return this;
  }

  /**
   * Get label
   * @return label
   */
  
  @Schema(name = "label", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("label")
  public @Nullable String getLabel() {
    return label;
  }

  @JsonProperty("label")
  public void setLabel(@Nullable String label) {
    this.label = label;
  }

  public AppAgentAbilitiesModel chatMemory(@Nullable Boolean chatMemory) {
    this.chatMemory = chatMemory;
    return this;
  }

  /**
   * Whether the agent remembers earlier messages.
   * @return chatMemory
   */
  
  @Schema(name = "chatMemory", description = "Whether the agent remembers earlier messages.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("chatMemory")
  public @Nullable Boolean getChatMemory() {
    return chatMemory;
  }

  @JsonProperty("chatMemory")
  public void setChatMemory(@Nullable Boolean chatMemory) {
    this.chatMemory = chatMemory;
  }

  public AppAgentAbilitiesModel mayAskByItself(@Nullable Boolean mayAskByItself) {
    this.mayAskByItself = mayAskByItself;
    return this;
  }

  /**
   * Whether the agent may ask for an approval by itself.
   * @return mayAskByItself
   */
  
  @Schema(name = "mayAskByItself", description = "Whether the agent may ask for an approval by itself.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("mayAskByItself")
  public @Nullable Boolean getMayAskByItself() {
    return mayAskByItself;
  }

  @JsonProperty("mayAskByItself")
  public void setMayAskByItself(@Nullable Boolean mayAskByItself) {
    this.mayAskByItself = mayAskByItself;
  }

  public AppAgentAbilitiesModel notesAndSkillChangesOff(@Nullable Boolean notesAndSkillChangesOff) {
    this.notesAndSkillChangesOff = notesAndSkillChangesOff;
    return this;
  }

  /**
   * Whether the agent keeps notes or changes skills elsewhere, which it does not do in an app.
   * @return notesAndSkillChangesOff
   */
  
  @Schema(name = "notesAndSkillChangesOff", description = "Whether the agent keeps notes or changes skills elsewhere, which it does not do in an app.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("notesAndSkillChangesOff")
  public @Nullable Boolean getNotesAndSkillChangesOff() {
    return notesAndSkillChangesOff;
  }

  @JsonProperty("notesAndSkillChangesOff")
  public void setNotesAndSkillChangesOff(@Nullable Boolean notesAndSkillChangesOff) {
    this.notesAndSkillChangesOff = notesAndSkillChangesOff;
  }

  public AppAgentAbilitiesModel rulesRead(@Nullable Boolean rulesRead) {
    this.rulesRead = rulesRead;
    return this;
  }

  /**
   * Whether the agent rules could be read. When false some tools may ask first or be blocked although their entries do not say so.
   * @return rulesRead
   */
  
  @Schema(name = "rulesRead", description = "Whether the agent rules could be read. When false some tools may ask first or be blocked although their entries do not say so.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("rulesRead")
  public @Nullable Boolean getRulesRead() {
    return rulesRead;
  }

  @JsonProperty("rulesRead")
  public void setRulesRead(@Nullable Boolean rulesRead) {
    this.rulesRead = rulesRead;
  }

  public AppAgentAbilitiesModel tools(List<@Valid AppAgentToolModel> tools) {
    this.tools = tools;
    return this;
  }

  public AppAgentAbilitiesModel addToolsItem(AppAgentToolModel toolsItem) {
    if (this.tools == null) {
      this.tools = new ArrayList<>();
    }
    this.tools.add(toolsItem);
    return this;
  }

  /**
   * Get tools
   * @return tools
   */
  
  @Schema(name = "tools", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("tools")
  public List<@Valid AppAgentToolModel> getTools() {
    return tools;
  }

  @JsonProperty("tools")
  public void setTools(List<@Valid AppAgentToolModel> tools) {
    this.tools = tools;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppAgentAbilitiesModel appAgentAbilities = (AppAgentAbilitiesModel) o;
    return Objects.equals(this.state, appAgentAbilities.state) &&
        Objects.equals(this.source, appAgentAbilities.source) &&
        Objects.equals(this.label, appAgentAbilities.label) &&
        Objects.equals(this.chatMemory, appAgentAbilities.chatMemory) &&
        Objects.equals(this.mayAskByItself, appAgentAbilities.mayAskByItself) &&
        Objects.equals(this.notesAndSkillChangesOff, appAgentAbilities.notesAndSkillChangesOff) &&
        Objects.equals(this.rulesRead, appAgentAbilities.rulesRead) &&
        Objects.equals(this.tools, appAgentAbilities.tools);
  }

  @Override
  public int hashCode() {
    return Objects.hash(state, source, label, chatMemory, mayAskByItself, notesAndSkillChangesOff, rulesRead, tools);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppAgentAbilitiesModel {\n");
    sb.append("    state: ").append(toIndentedString(state)).append("\n");
    sb.append("    source: ").append(toIndentedString(source)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
    sb.append("    chatMemory: ").append(toIndentedString(chatMemory)).append("\n");
    sb.append("    mayAskByItself: ").append(toIndentedString(mayAskByItself)).append("\n");
    sb.append("    notesAndSkillChangesOff: ").append(toIndentedString(notesAndSkillChangesOff)).append("\n");
    sb.append("    rulesRead: ").append(toIndentedString(rulesRead)).append("\n");
    sb.append("    tools: ").append(toIndentedString(tools)).append("\n");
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

