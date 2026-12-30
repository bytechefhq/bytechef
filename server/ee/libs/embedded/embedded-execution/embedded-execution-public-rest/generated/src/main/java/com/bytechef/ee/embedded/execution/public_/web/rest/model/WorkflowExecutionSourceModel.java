package com.bytechef.ee.embedded.execution.public_.web.rest.model;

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
 * What a workflow execution belongs to: an integration instance (INTEGRATION) or an automation of the connected user (AUTOMATION).
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-28T12:30:22.250238+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public enum WorkflowExecutionSourceModel {
  
  INTEGRATION("INTEGRATION"),
  
  AUTOMATION("AUTOMATION");

  private final String value;

  WorkflowExecutionSourceModel(String value) {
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
  public static WorkflowExecutionSourceModel fromValue(String value) {
    for (WorkflowExecutionSourceModel b : WorkflowExecutionSourceModel.values()) {
      if (b.value.equalsIgnoreCase(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

