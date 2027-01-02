package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedKindModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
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
 * A need of a project version that is not confirmed for an app instance.
 */

@Schema(name = "AppMissingNeed", description = "A need of a project version that is not confirmed for an app instance.")
@JsonTypeName("AppMissingNeed")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T18:30:35.640166+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppMissingNeedModel {

  private @Nullable AppNeedKindModel kind;

  private @Nullable String key;

  private @Nullable String needHash;

  private Map<String, Object> need = new HashMap<>();

  private @Nullable String label;

  private @Nullable String linkColumn;

  public AppMissingNeedModel kind(@Nullable AppNeedKindModel kind) {
    this.kind = kind;
    return this;
  }

  /**
   * Get kind
   * @return kind
   */
  @Valid 
  @Schema(name = "kind", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("kind")
  public @Nullable AppNeedKindModel getKind() {
    return kind;
  }

  @JsonProperty("kind")
  public void setKind(@Nullable AppNeedKindModel kind) {
    this.kind = kind;
  }

  public AppMissingNeedModel key(@Nullable String key) {
    this.key = key;
    return this;
  }

  /**
   * Get key
   * @return key
   */
  
  @Schema(name = "key", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("key")
  public @Nullable String getKey() {
    return key;
  }

  @JsonProperty("key")
  public void setKey(@Nullable String key) {
    this.key = key;
  }

  public AppMissingNeedModel needHash(@Nullable String needHash) {
    this.needHash = needHash;
    return this;
  }

  /**
   * Get needHash
   * @return needHash
   */
  
  @Schema(name = "needHash", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("needHash")
  public @Nullable String getNeedHash() {
    return needHash;
  }

  @JsonProperty("needHash")
  public void setNeedHash(@Nullable String needHash) {
    this.needHash = needHash;
  }

  public AppMissingNeedModel need(Map<String, Object> need) {
    this.need = need;
    return this;
  }

  public AppMissingNeedModel putNeedItem(String key, Object needItem) {
    if (this.need == null) {
      this.need = new HashMap<>();
    }
    this.need.put(key, needItem);
    return this;
  }

  /**
   * Get need
   * @return need
   */
  
  @Schema(name = "need", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("need")
  public Map<String, Object> getNeed() {
    return need;
  }

  @JsonProperty("need")
  public void setNeed(Map<String, Object> need) {
    this.need = need;
  }

  public AppMissingNeedModel label(@Nullable String label) {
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

  public AppMissingNeedModel linkColumn(@Nullable String linkColumn) {
    this.linkColumn = linkColumn;
    return this;
  }

  /**
   * The link column that now points to another table than the confirmed one.
   * @return linkColumn
   */
  
  @Schema(name = "linkColumn", description = "The link column that now points to another table than the confirmed one.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("linkColumn")
  public @Nullable String getLinkColumn() {
    return linkColumn;
  }

  @JsonProperty("linkColumn")
  public void setLinkColumn(@Nullable String linkColumn) {
    this.linkColumn = linkColumn;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppMissingNeedModel appMissingNeed = (AppMissingNeedModel) o;
    return Objects.equals(this.kind, appMissingNeed.kind) &&
        Objects.equals(this.key, appMissingNeed.key) &&
        Objects.equals(this.needHash, appMissingNeed.needHash) &&
        Objects.equals(this.need, appMissingNeed.need) &&
        Objects.equals(this.label, appMissingNeed.label) &&
        Objects.equals(this.linkColumn, appMissingNeed.linkColumn);
  }

  @Override
  public int hashCode() {
    return Objects.hash(kind, key, needHash, need, label, linkColumn);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppMissingNeedModel {\n");
    sb.append("    kind: ").append(toIndentedString(kind)).append("\n");
    sb.append("    key: ").append(toIndentedString(key)).append("\n");
    sb.append("    needHash: ").append(toIndentedString(needHash)).append("\n");
    sb.append("    need: ").append(toIndentedString(need)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
    sb.append("    linkColumn: ").append(toIndentedString(linkColumn)).append("\n");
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

