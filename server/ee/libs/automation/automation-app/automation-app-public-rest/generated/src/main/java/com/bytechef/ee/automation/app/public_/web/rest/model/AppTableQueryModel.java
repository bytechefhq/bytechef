package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableConditionModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableSortModel;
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
 * AppTableQueryModel
 */

@JsonTypeName("AppTableQuery")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableQueryModel {

  private List<List<@Valid AppTableConditionModel>> conditions = new ArrayList<>();

  private List<@Valid AppTableSortModel> sorts = new ArrayList<>();

  private Integer limit = 50;

  private Integer offset = 0;

  public AppTableQueryModel conditions(List<List<@Valid AppTableConditionModel>> conditions) {
    this.conditions = conditions;
    return this;
  }

  public AppTableQueryModel addConditionsItem(List<@Valid AppTableConditionModel> conditionsItem) {
    if (this.conditions == null) {
      this.conditions = new ArrayList<>();
    }
    this.conditions.add(conditionsItem);
    return this;
  }

  /**
   * Groups of conditions: a row fits when it fits every condition of at least one group.
   * @return conditions
   */
  @Size(max = 20) 
  @Schema(name = "conditions", description = "Groups of conditions: a row fits when it fits every condition of at least one group.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("conditions")
  public List<List<@Valid AppTableConditionModel>> getConditions() {
    return conditions;
  }

  @JsonProperty("conditions")
  public void setConditions(List<List<@Valid AppTableConditionModel>> conditions) {
    this.conditions = conditions;
  }

  public AppTableQueryModel sorts(List<@Valid AppTableSortModel> sorts) {
    this.sorts = sorts;
    return this;
  }

  public AppTableQueryModel addSortsItem(AppTableSortModel sortsItem) {
    if (this.sorts == null) {
      this.sorts = new ArrayList<>();
    }
    this.sorts.add(sortsItem);
    return this;
  }

  /**
   * Get sorts
   * @return sorts
   */
  @Size(max = 10) 
  @Schema(name = "sorts", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("sorts")
  public List<@Valid AppTableSortModel> getSorts() {
    return sorts;
  }

  @JsonProperty("sorts")
  public void setSorts(List<@Valid AppTableSortModel> sorts) {
    this.sorts = sorts;
  }

  public AppTableQueryModel limit(Integer limit) {
    this.limit = limit;
    return this;
  }

  /**
   * Get limit
   * minimum: 1
   * maximum: 200
   * @return limit
   */
  @Min(value = 1) @Max(value = 200) 
  @Schema(name = "limit", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("limit")
  public Integer getLimit() {
    return limit;
  }

  @JsonProperty("limit")
  public void setLimit(Integer limit) {
    this.limit = limit;
  }

  public AppTableQueryModel offset(Integer offset) {
    this.offset = offset;
    return this;
  }

  /**
   * Get offset
   * minimum: 0
   * @return offset
   */
  @Min(value = 0) 
  @Schema(name = "offset", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("offset")
  public Integer getOffset() {
    return offset;
  }

  @JsonProperty("offset")
  public void setOffset(Integer offset) {
    this.offset = offset;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableQueryModel appTableQuery = (AppTableQueryModel) o;
    return Objects.equals(this.conditions, appTableQuery.conditions) &&
        Objects.equals(this.sorts, appTableQuery.sorts) &&
        Objects.equals(this.limit, appTableQuery.limit) &&
        Objects.equals(this.offset, appTableQuery.offset);
  }

  @Override
  public int hashCode() {
    return Objects.hash(conditions, sorts, limit, offset);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableQueryModel {\n");
    sb.append("    conditions: ").append(toIndentedString(conditions)).append("\n");
    sb.append("    sorts: ").append(toIndentedString(sorts)).append("\n");
    sb.append("    limit: ").append(toIndentedString(limit)).append("\n");
    sb.append("    offset: ").append(toIndentedString(offset)).append("\n");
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

