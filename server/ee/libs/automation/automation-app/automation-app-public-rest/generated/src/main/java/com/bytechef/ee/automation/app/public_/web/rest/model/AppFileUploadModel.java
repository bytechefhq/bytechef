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
 * An uploaded file that no row has yet.
 */

@Schema(name = "AppFileUpload", description = "An uploaded file that no row has yet.")
@JsonTypeName("AppFileUpload")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-27T03:51:08.180609+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppFileUploadModel {

  private String uploadId;

  private String name;

  private Long size;

  private String type;

  private Boolean isPicture;

  public AppFileUploadModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppFileUploadModel(String uploadId, String name, Long size, String type, Boolean isPicture) {
    this.uploadId = uploadId;
    this.name = name;
    this.size = size;
    this.type = type;
    this.isPicture = isPicture;
  }

  public AppFileUploadModel uploadId(String uploadId) {
    this.uploadId = uploadId;
    return this;
  }

  /**
   * The id that a row takes the file with.
   * @return uploadId
   */
  @NotNull 
  @Schema(name = "uploadId", description = "The id that a row takes the file with.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("uploadId")
  public String getUploadId() {
    return uploadId;
  }

  @JsonProperty("uploadId")
  public void setUploadId(String uploadId) {
    this.uploadId = uploadId;
  }

  public AppFileUploadModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * Get name
   * @return name
   */
  @NotNull 
  @Schema(name = "name", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public AppFileUploadModel size(Long size) {
    this.size = size;
    return this;
  }

  /**
   * The size in bytes.
   * @return size
   */
  @NotNull 
  @Schema(name = "size", description = "The size in bytes.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("size")
  public Long getSize() {
    return size;
  }

  @JsonProperty("size")
  public void setSize(Long size) {
    this.size = size;
  }

  public AppFileUploadModel type(String type) {
    this.type = type;
    return this;
  }

  /**
   * The content type of the file. It can come from the name of the file, so an app never decides by it whether to show the file in a page; isPicture says that.
   * @return type
   */
  @NotNull 
  @Schema(name = "type", description = "The content type of the file. It can come from the name of the file, so an app never decides by it whether to show the file in a page; isPicture says that.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("type")
  public String getType() {
    return type;
  }

  @JsonProperty("type")
  public void setType(String type) {
    this.type = type;
  }

  public AppFileUploadModel isPicture(Boolean isPicture) {
    this.isPicture = isPicture;
    return this;
  }

  /**
   * Whether the file is a picture that an app may show in a page. An app offers any other file as a download only.
   * @return isPicture
   */
  @NotNull 
  @Schema(name = "isPicture", description = "Whether the file is a picture that an app may show in a page. An app offers any other file as a download only.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("isPicture")
  public Boolean getIsPicture() {
    return isPicture;
  }

  @JsonProperty("isPicture")
  public void setIsPicture(Boolean isPicture) {
    this.isPicture = isPicture;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppFileUploadModel appFileUpload = (AppFileUploadModel) o;
    return Objects.equals(this.uploadId, appFileUpload.uploadId) &&
        Objects.equals(this.name, appFileUpload.name) &&
        Objects.equals(this.size, appFileUpload.size) &&
        Objects.equals(this.type, appFileUpload.type) &&
        Objects.equals(this.isPicture, appFileUpload.isPicture);
  }

  @Override
  public int hashCode() {
    return Objects.hash(uploadId, name, size, type, isPicture);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppFileUploadModel {\n");
    sb.append("    uploadId: ").append(toIndentedString(uploadId)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    size: ").append(toIndentedString(size)).append("\n");
    sb.append("    type: ").append(toIndentedString(type)).append("\n");
    sb.append("    isPicture: ").append(toIndentedString(isPicture)).append("\n");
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

