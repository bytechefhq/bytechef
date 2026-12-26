package com.bytechef.ee.automation.data.table.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonValue;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The type of a column.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-26T15:57:58.970624+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public enum ColumnTypeModel {
  
  STRING("STRING"),
  
  NUMBER("NUMBER"),
  
  INTEGER("INTEGER"),
  
  DATE("DATE"),
  
  DATE_TIME("DATE_TIME"),
  
  BOOLEAN("BOOLEAN"),
  
  LINK("LINK"),
  
  FILE("FILE");

  private final String value;

  ColumnTypeModel(String value) {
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
  public static ColumnTypeModel fromValue(String value) {
    for (ColumnTypeModel b : ColumnTypeModel.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

