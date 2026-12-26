package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedKindModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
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
 * A need confirmed for an app instance, with what fills it.
 */

@Schema(name = "AppConfirmedNeed", description = "A need confirmed for an app instance, with what fills it.")
@JsonTypeName("AppConfirmedNeed")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-25T13:00:31.593025+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppConfirmedNeedModel {

  private @Nullable AppNeedKindModel kind;

  private @Nullable String key;

  private @Nullable String needHash;

  private Map<String, Object> need = new HashMap<>();

  private @Nullable Long fillingId;

  private @Nullable Boolean usedByLiveVersion;

  private List<Map<String, Object>> liveNeeds = new ArrayList<>();

  public AppConfirmedNeedModel kind(@Nullable AppNeedKindModel kind) {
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

  public AppConfirmedNeedModel key(@Nullable String key) {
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

  public AppConfirmedNeedModel needHash(@Nullable String needHash) {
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

  public AppConfirmedNeedModel need(Map<String, Object> need) {
    this.need = need;
    return this;
  }

  public AppConfirmedNeedModel putNeedItem(String key, Object needItem) {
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

  public AppConfirmedNeedModel fillingId(@Nullable Long fillingId) {
    this.fillingId = fillingId;
    return this;
  }

  /**
   * The id of what fills the need. A workflow of the app's own project has none.
   * @return fillingId
   */
  
  @Schema(name = "fillingId", description = "The id of what fills the need. A workflow of the app's own project has none.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("fillingId")
  public @Nullable Long getFillingId() {
    return fillingId;
  }

  @JsonProperty("fillingId")
  public void setFillingId(@Nullable Long fillingId) {
    this.fillingId = fillingId;
  }

  public AppConfirmedNeedModel usedByLiveVersion(@Nullable Boolean usedByLiveVersion) {
    this.usedByLiveVersion = usedByLiveVersion;
    return this;
  }

  /**
   * Get usedByLiveVersion
   * @return usedByLiveVersion
   */
  
  @Schema(name = "usedByLiveVersion", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("usedByLiveVersion")
  public @Nullable Boolean getUsedByLiveVersion() {
    return usedByLiveVersion;
  }

  @JsonProperty("usedByLiveVersion")
  public void setUsedByLiveVersion(@Nullable Boolean usedByLiveVersion) {
    this.usedByLiveVersion = usedByLiveVersion;
  }

  public AppConfirmedNeedModel liveNeeds(List<Map<String, Object>> liveNeeds) {
    this.liveNeeds = liveNeeds;
    return this;
  }

  public AppConfirmedNeedModel addLiveNeedsItem(Map<String, Object> liveNeedsItem) {
    if (this.liveNeeds == null) {
      this.liveNeeds = new ArrayList<>();
    }
    this.liveNeeds.add(liveNeedsItem);
    return this;
  }

  /**
   * The needs of the live versions of the app that this row serves, each as that version declares it. They can differ from the confirmed need, for example when a version only adds an owner column. For a preview it is the accepted need of the draft. Empty when no live version uses the row.
   * @return liveNeeds
   */
  
  @Schema(name = "liveNeeds", description = "The needs of the live versions of the app that this row serves, each as that version declares it. They can differ from the confirmed need, for example when a version only adds an owner column. For a preview it is the accepted need of the draft. Empty when no live version uses the row.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("liveNeeds")
  public List<Map<String, Object>> getLiveNeeds() {
    return liveNeeds;
  }

  @JsonProperty("liveNeeds")
  public void setLiveNeeds(List<Map<String, Object>> liveNeeds) {
    this.liveNeeds = liveNeeds;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppConfirmedNeedModel appConfirmedNeed = (AppConfirmedNeedModel) o;
    return Objects.equals(this.kind, appConfirmedNeed.kind) &&
        Objects.equals(this.key, appConfirmedNeed.key) &&
        Objects.equals(this.needHash, appConfirmedNeed.needHash) &&
        Objects.equals(this.need, appConfirmedNeed.need) &&
        Objects.equals(this.fillingId, appConfirmedNeed.fillingId) &&
        Objects.equals(this.usedByLiveVersion, appConfirmedNeed.usedByLiveVersion) &&
        Objects.equals(this.liveNeeds, appConfirmedNeed.liveNeeds);
  }

  @Override
  public int hashCode() {
    return Objects.hash(kind, key, needHash, need, fillingId, usedByLiveVersion, liveNeeds);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppConfirmedNeedModel {\n");
    sb.append("    kind: ").append(toIndentedString(kind)).append("\n");
    sb.append("    key: ").append(toIndentedString(key)).append("\n");
    sb.append("    needHash: ").append(toIndentedString(needHash)).append("\n");
    sb.append("    need: ").append(toIndentedString(need)).append("\n");
    sb.append("    fillingId: ").append(toIndentedString(fillingId)).append("\n");
    sb.append("    usedByLiveVersion: ").append(toIndentedString(usedByLiveVersion)).append("\n");
    sb.append("    liveNeeds: ").append(toIndentedString(liveNeeds)).append("\n");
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

