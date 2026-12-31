package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
 * AppRequestAnswerInputModel
 */

@JsonTypeName("AppRequestAnswerInput")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T15:01:29.975170+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppRequestAnswerInputModel {

  private List<Integer> optionIndexes = new ArrayList<>();

  private JsonNullable<@Size(max = 4000) String> other = JsonNullable.<String>undefined();

  public AppRequestAnswerInputModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppRequestAnswerInputModel(List<Integer> optionIndexes) {
    this.optionIndexes = optionIndexes;
  }

  public AppRequestAnswerInputModel optionIndexes(List<Integer> optionIndexes) {
    this.optionIndexes = optionIndexes;
    return this;
  }

  public AppRequestAnswerInputModel addOptionIndexesItem(Integer optionIndexesItem) {
    if (this.optionIndexes == null) {
      this.optionIndexes = new ArrayList<>();
    }
    this.optionIndexes.add(optionIndexesItem);
    return this;
  }

  /**
   * The positions of the chosen options, starting at 0; empty without a choice.
   * @return optionIndexes
   */
  @NotNull 
  @Schema(name = "optionIndexes", description = "The positions of the chosen options, starting at 0; empty without a choice.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("optionIndexes")
  public List<Integer> getOptionIndexes() {
    return optionIndexes;
  }

  @JsonProperty("optionIndexes")
  public void setOptionIndexes(List<Integer> optionIndexes) {
    this.optionIndexes = optionIndexes;
  }

  public AppRequestAnswerInputModel other(String other) {
    this.other = JsonNullable.of(other);
    return this;
  }

  /**
   * An own answer, at most 4000 characters.
   * @return other
   */
  @Size(max = 4000) 
  @Schema(name = "other", description = "An own answer, at most 4000 characters.", requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true)
  @JsonProperty("other")
  public JsonNullable<@Size(max = 4000) String> getOther() {
    return other;
  }

  public void setOther(JsonNullable<String> other) {
    this.other = other;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppRequestAnswerInputModel appRequestAnswerInput = (AppRequestAnswerInputModel) o;
    return Objects.equals(this.optionIndexes, appRequestAnswerInput.optionIndexes) &&
        equalsNullable(this.other, appRequestAnswerInput.other);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(optionIndexes, hashCodeNullable(other));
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
    sb.append("class AppRequestAnswerInputModel {\n");
    sb.append("    optionIndexes: ").append(toIndentedString(optionIndexes)).append("\n");
    sb.append("    other: ").append(toIndentedString(other)).append("\n");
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

