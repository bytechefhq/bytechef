package com.bytechef.ee.embedded.webhook.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.embedded.webhook.public_.web.rest.model.ErrorsInnerModel;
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
 * FireAppEvent400ResponseModel
 */

@JsonTypeName("fireAppEvent_400_response")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-29T01:55:44.380930+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class FireAppEvent400ResponseModel {

  private List<@Valid ErrorsInnerModel> errors = new ArrayList<>();

  public FireAppEvent400ResponseModel errors(List<@Valid ErrorsInnerModel> errors) {
    this.errors = errors;
    return this;
  }

  public FireAppEvent400ResponseModel addErrorsItem(ErrorsInnerModel errorsItem) {
    if (this.errors == null) {
      this.errors = new ArrayList<>();
    }
    this.errors.add(errorsItem);
    return this;
  }

  /**
   * Get errors
   * @return errors
   */
  
  @Schema(name = "errors", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("errors")
  public List<@Valid ErrorsInnerModel> getErrors() {
    return errors;
  }

  @JsonProperty("errors")
  public void setErrors(List<@Valid ErrorsInnerModel> errors) {
    this.errors = errors;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    FireAppEvent400ResponseModel fireAppEvent400Response = (FireAppEvent400ResponseModel) o;
    return Objects.equals(this.errors, fireAppEvent400Response.errors);
  }

  @Override
  public int hashCode() {
    return Objects.hash(errors);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class FireAppEvent400ResponseModel {\n");
    sb.append("    errors: ").append(toIndentedString(errors)).append("\n");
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

