package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * AppFileQueryModel
 */

@JsonTypeName("AppFileQuery")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-27T01:56:15.258619+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppFileQueryModel {

  private JsonNullable<Object> rowId = JsonNullable.<Object>undefined();

  private String column;

  /**
   * What the file is read for. SHOW: the app shows it on the screen, and the read is not listed in the activity of the app. SAVE, or nothing: a person gets the file, and the read is listed.
   */
  public enum PurposeEnum {
    SAVE("SAVE"),
    
    SHOW("SHOW");

    private final String value;

    PurposeEnum(String value) {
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
    public static PurposeEnum fromValue(String value) {
      for (PurposeEnum b : PurposeEnum.values()) {
        if (b.value.equals(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private @Nullable PurposeEnum purpose;

  public AppFileQueryModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppFileQueryModel(Object rowId, String column) {
    this.rowId = JsonNullable.of(rowId);
    this.column = column;
  }

  public AppFileQueryModel rowId(Object rowId) {
    this.rowId = JsonNullable.of(rowId);
    return this;
  }

  /**
   * The id of the row, an integer or a string.
   * @return rowId
   */
  /* @Present */ 
  @Schema(name = "rowId", description = "The id of the row, an integer or a string.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("rowId")
  public JsonNullable<Object> getRowId() {
    return rowId;
  }

  @JsonProperty("rowId")
  public void setRowId(JsonNullable<Object> rowId) {
    this.rowId = rowId;
  }

  public AppFileQueryModel column(String column) {
    this.column = column;
    return this;
  }

  /**
   * The file column.
   * @return column
   */
  @NotNull 
  @Schema(name = "column", description = "The file column.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("column")
  public String getColumn() {
    return column;
  }

  @JsonProperty("column")
  public void setColumn(String column) {
    this.column = column;
  }

  public AppFileQueryModel purpose(@Nullable PurposeEnum purpose) {
    this.purpose = purpose;
    return this;
  }

  /**
   * What the file is read for. SHOW: the app shows it on the screen, and the read is not listed in the activity of the app. SAVE, or nothing: a person gets the file, and the read is listed.
   * @return purpose
   */
  
  @Schema(name = "purpose", description = "What the file is read for. SHOW: the app shows it on the screen, and the read is not listed in the activity of the app. SAVE, or nothing: a person gets the file, and the read is listed.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("purpose")
  public @Nullable PurposeEnum getPurpose() {
    return purpose;
  }

  @JsonProperty("purpose")
  public void setPurpose(@Nullable PurposeEnum purpose) {
    this.purpose = purpose;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppFileQueryModel appFileQuery = (AppFileQueryModel) o;
    return Objects.equals(this.rowId, appFileQuery.rowId) &&
        Objects.equals(this.column, appFileQuery.column) &&
        Objects.equals(this.purpose, appFileQuery.purpose);
  }

  @Override
  public int hashCode() {
    return Objects.hash(rowId, column, purpose);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppFileQueryModel {\n");
    sb.append("    rowId: ").append(toIndentedString(rowId)).append("\n");
    sb.append("    column: ").append(toIndentedString(column)).append("\n");
    sb.append("    purpose: ").append(toIndentedString(purpose)).append("\n");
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

