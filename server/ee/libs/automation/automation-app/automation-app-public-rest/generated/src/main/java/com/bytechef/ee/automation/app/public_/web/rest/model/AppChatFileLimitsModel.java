package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * The limits for the files of a message.
 */

@Schema(name = "AppChatFileLimits", description = "The limits for the files of a message.")
@JsonTypeName("AppChatFileLimits")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T08:56:25.148764+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppChatFileLimitsModel {

  private Integer maxCount;

  private Long maxPictureSizeBytes;

  private Long maxTextSizeBytes;

  public AppChatFileLimitsModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppChatFileLimitsModel(Integer maxCount, Long maxPictureSizeBytes, Long maxTextSizeBytes) {
    this.maxCount = maxCount;
    this.maxPictureSizeBytes = maxPictureSizeBytes;
    this.maxTextSizeBytes = maxTextSizeBytes;
  }

  public AppChatFileLimitsModel maxCount(Integer maxCount) {
    this.maxCount = maxCount;
    return this;
  }

  /**
   * Get maxCount
   * @return maxCount
   */
  @NotNull 
  @Schema(name = "maxCount", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("maxCount")
  public Integer getMaxCount() {
    return maxCount;
  }

  @JsonProperty("maxCount")
  public void setMaxCount(Integer maxCount) {
    this.maxCount = maxCount;
  }

  public AppChatFileLimitsModel maxPictureSizeBytes(Long maxPictureSizeBytes) {
    this.maxPictureSizeBytes = maxPictureSizeBytes;
    return this;
  }

  /**
   * Get maxPictureSizeBytes
   * @return maxPictureSizeBytes
   */
  @NotNull 
  @Schema(name = "maxPictureSizeBytes", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("maxPictureSizeBytes")
  public Long getMaxPictureSizeBytes() {
    return maxPictureSizeBytes;
  }

  @JsonProperty("maxPictureSizeBytes")
  public void setMaxPictureSizeBytes(Long maxPictureSizeBytes) {
    this.maxPictureSizeBytes = maxPictureSizeBytes;
  }

  public AppChatFileLimitsModel maxTextSizeBytes(Long maxTextSizeBytes) {
    this.maxTextSizeBytes = maxTextSizeBytes;
    return this;
  }

  /**
   * Get maxTextSizeBytes
   * @return maxTextSizeBytes
   */
  @NotNull 
  @Schema(name = "maxTextSizeBytes", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("maxTextSizeBytes")
  public Long getMaxTextSizeBytes() {
    return maxTextSizeBytes;
  }

  @JsonProperty("maxTextSizeBytes")
  public void setMaxTextSizeBytes(Long maxTextSizeBytes) {
    this.maxTextSizeBytes = maxTextSizeBytes;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppChatFileLimitsModel appChatFileLimits = (AppChatFileLimitsModel) o;
    return Objects.equals(this.maxCount, appChatFileLimits.maxCount) &&
        Objects.equals(this.maxPictureSizeBytes, appChatFileLimits.maxPictureSizeBytes) &&
        Objects.equals(this.maxTextSizeBytes, appChatFileLimits.maxTextSizeBytes);
  }

  @Override
  public int hashCode() {
    return Objects.hash(maxCount, maxPictureSizeBytes, maxTextSizeBytes);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppChatFileLimitsModel {\n");
    sb.append("    maxCount: ").append(toIndentedString(maxCount)).append("\n");
    sb.append("    maxPictureSizeBytes: ").append(toIndentedString(maxPictureSizeBytes)).append("\n");
    sb.append("    maxTextSizeBytes: ").append(toIndentedString(maxTextSizeBytes)).append("\n");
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

