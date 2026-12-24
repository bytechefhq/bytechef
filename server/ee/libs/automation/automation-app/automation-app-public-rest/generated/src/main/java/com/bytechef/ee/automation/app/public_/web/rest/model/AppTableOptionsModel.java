package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableOptionModel;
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
 * AppTableOptionsModel
 */

@JsonTypeName("AppTableOptions")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableOptionsModel {

  private List<@Valid AppTableOptionModel> options = new ArrayList<>();

  private Boolean isTruncated;

  public AppTableOptionsModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableOptionsModel(List<@Valid AppTableOptionModel> options, Boolean isTruncated) {
    this.options = options;
    this.isTruncated = isTruncated;
  }

  public AppTableOptionsModel options(List<@Valid AppTableOptionModel> options) {
    this.options = options;
    return this;
  }

  public AppTableOptionsModel addOptionsItem(AppTableOptionModel optionsItem) {
    if (this.options == null) {
      this.options = new ArrayList<>();
    }
    this.options.add(optionsItem);
    return this;
  }

  /**
   * Get options
   * @return options
   */
  @NotNull 
  @Schema(name = "options", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("options")
  public List<@Valid AppTableOptionModel> getOptions() {
    return options;
  }

  @JsonProperty("options")
  public void setOptions(List<@Valid AppTableOptionModel> options) {
    this.options = options;
  }

  public AppTableOptionsModel isTruncated(Boolean isTruncated) {
    this.isTruncated = isTruncated;
    return this;
  }

  /**
   * True when there are more rows to choose from.
   * @return isTruncated
   */
  @NotNull 
  @Schema(name = "isTruncated", description = "True when there are more rows to choose from.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("isTruncated")
  public Boolean getIsTruncated() {
    return isTruncated;
  }

  @JsonProperty("isTruncated")
  public void setIsTruncated(Boolean isTruncated) {
    this.isTruncated = isTruncated;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableOptionsModel appTableOptions = (AppTableOptionsModel) o;
    return Objects.equals(this.options, appTableOptions.options) &&
        Objects.equals(this.isTruncated, appTableOptions.isTruncated);
  }

  @Override
  public int hashCode() {
    return Objects.hash(options, isTruncated);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableOptionsModel {\n");
    sb.append("    options: ").append(toIndentedString(options)).append("\n");
    sb.append("    isTruncated: ").append(toIndentedString(isTruncated)).append("\n");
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

