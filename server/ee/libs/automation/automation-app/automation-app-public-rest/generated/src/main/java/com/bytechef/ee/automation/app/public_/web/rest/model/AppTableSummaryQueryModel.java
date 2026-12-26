package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableConditionModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableGroupByModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableMeasureModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableSortModel;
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
 * AppTableSummaryQueryModel
 */

@JsonTypeName("AppTableSummaryQuery")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableSummaryQueryModel {

  private List<List<@Valid AppTableConditionModel>> conditions = new ArrayList<>();

  private List<@Valid AppTableGroupByModel> groupBy = new ArrayList<>();

  private List<@Valid AppTableMeasureModel> measures = new ArrayList<>();

  private List<@Valid AppTableSortModel> sorts = new ArrayList<>();

  private Integer limit = 100;

  private JsonNullable<String> timeZone = JsonNullable.<String>undefined();

  public AppTableSummaryQueryModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableSummaryQueryModel(List<@Valid AppTableMeasureModel> measures) {
    this.measures = measures;
  }

  public AppTableSummaryQueryModel conditions(List<List<@Valid AppTableConditionModel>> conditions) {
    this.conditions = conditions;
    return this;
  }

  public AppTableSummaryQueryModel addConditionsItem(List<@Valid AppTableConditionModel> conditionsItem) {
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

  public AppTableSummaryQueryModel groupBy(List<@Valid AppTableGroupByModel> groupBy) {
    this.groupBy = groupBy;
    return this;
  }

  public AppTableSummaryQueryModel addGroupByItem(AppTableGroupByModel groupByItem) {
    if (this.groupBy == null) {
      this.groupBy = new ArrayList<>();
    }
    this.groupBy.add(groupByItem);
    return this;
  }

  /**
   * Get groupBy
   * @return groupBy
   */
  @Size(max = 2) 
  @Schema(name = "groupBy", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("groupBy")
  public List<@Valid AppTableGroupByModel> getGroupBy() {
    return groupBy;
  }

  @JsonProperty("groupBy")
  public void setGroupBy(List<@Valid AppTableGroupByModel> groupBy) {
    this.groupBy = groupBy;
  }

  public AppTableSummaryQueryModel measures(List<@Valid AppTableMeasureModel> measures) {
    this.measures = measures;
    return this;
  }

  public AppTableSummaryQueryModel addMeasuresItem(AppTableMeasureModel measuresItem) {
    if (this.measures == null) {
      this.measures = new ArrayList<>();
    }
    this.measures.add(measuresItem);
    return this;
  }

  /**
   * Get measures
   * @return measures
   */
  @NotNull @Size(min = 1, max = 5) 
  @Schema(name = "measures", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("measures")
  public List<@Valid AppTableMeasureModel> getMeasures() {
    return measures;
  }

  @JsonProperty("measures")
  public void setMeasures(List<@Valid AppTableMeasureModel> measures) {
    this.measures = measures;
  }

  public AppTableSummaryQueryModel sorts(List<@Valid AppTableSortModel> sorts) {
    this.sorts = sorts;
    return this;
  }

  public AppTableSummaryQueryModel addSortsItem(AppTableSortModel sortsItem) {
    if (this.sorts == null) {
      this.sorts = new ArrayList<>();
    }
    this.sorts.add(sortsItem);
    return this;
  }

  /**
   * Sorts by a group column or by the name of a measure.
   * @return sorts
   */
  @Size(max = 7) 
  @Schema(name = "sorts", description = "Sorts by a group column or by the name of a measure.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("sorts")
  public List<@Valid AppTableSortModel> getSorts() {
    return sorts;
  }

  @JsonProperty("sorts")
  public void setSorts(List<@Valid AppTableSortModel> sorts) {
    this.sorts = sorts;
  }

  public AppTableSummaryQueryModel limit(Integer limit) {
    this.limit = limit;
    return this;
  }

  /**
   * Get limit
   * minimum: 1
   * maximum: 500
   * @return limit
   */
  @Min(value = 1) @Max(value = 500) 
  @Schema(name = "limit", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("limit")
  public Integer getLimit() {
    return limit;
  }

  @JsonProperty("limit")
  public void setLimit(Integer limit) {
    this.limit = limit;
  }

  public AppTableSummaryQueryModel timeZone(String timeZone) {
    this.timeZone = JsonNullable.of(timeZone);
    return this;
  }

  /**
   * The time zone date and time columns are grouped in; UTC when omitted or unknown.
   * @return timeZone
   */
  
  @Schema(name = "timeZone", description = "The time zone date and time columns are grouped in; UTC when omitted or unknown.", requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true)
  @JsonProperty("timeZone")
  public JsonNullable<String> getTimeZone() {
    return timeZone;
  }

  public void setTimeZone(JsonNullable<String> timeZone) {
    this.timeZone = timeZone;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableSummaryQueryModel appTableSummaryQuery = (AppTableSummaryQueryModel) o;
    return Objects.equals(this.conditions, appTableSummaryQuery.conditions) &&
        Objects.equals(this.groupBy, appTableSummaryQuery.groupBy) &&
        Objects.equals(this.measures, appTableSummaryQuery.measures) &&
        Objects.equals(this.sorts, appTableSummaryQuery.sorts) &&
        Objects.equals(this.limit, appTableSummaryQuery.limit) &&
        equalsNullable(this.timeZone, appTableSummaryQuery.timeZone);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(conditions, groupBy, measures, sorts, limit, hashCodeNullable(timeZone));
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
    sb.append("class AppTableSummaryQueryModel {\n");
    sb.append("    conditions: ").append(toIndentedString(conditions)).append("\n");
    sb.append("    groupBy: ").append(toIndentedString(groupBy)).append("\n");
    sb.append("    measures: ").append(toIndentedString(measures)).append("\n");
    sb.append("    sorts: ").append(toIndentedString(sorts)).append("\n");
    sb.append("    limit: ").append(toIndentedString(limit)).append("\n");
    sb.append("    timeZone: ").append(toIndentedString(timeZone)).append("\n");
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

