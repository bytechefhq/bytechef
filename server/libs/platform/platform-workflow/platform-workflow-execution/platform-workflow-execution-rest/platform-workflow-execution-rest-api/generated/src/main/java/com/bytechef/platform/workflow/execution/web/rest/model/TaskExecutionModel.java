package com.bytechef.platform.workflow.execution.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.platform.workflow.execution.web.rest.model.ClusterElementCallModel;
import com.bytechef.platform.workflow.execution.web.rest.model.ClusterElementCallRecordModel;
import com.bytechef.platform.workflow.execution.web.rest.model.ExecutionErrorModel;
import com.bytechef.platform.workflow.execution.web.rest.model.JobModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * Adds execution semantics to a task.
 */

@Schema(name = "TaskExecution", description = "Adds execution semantics to a task.")
@JsonTypeName("TaskExecution")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-28T19:06:39.209332+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class TaskExecutionModel {

  private @Nullable String createdBy;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime createdDate;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime endDate;

  private @Nullable ExecutionErrorModel error;

  private @Nullable Long executionTime;

  private @Nullable String icon;

  private @Nullable String id;

  private @Nullable String idempotencyKey;

  private Map<String, Object> input = new HashMap<>();

  private String jobId;

  private @Nullable String lastModifiedBy;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime lastModifiedDate;

  private @Nullable Integer maxRetries;

  private @Nullable Object output;

  private @Nullable String parentId;

  private Integer priority;

  private @Nullable Integer progress;

  private @Nullable Integer retryAttempts;

  private @Nullable String retryDelay;

  private @Nullable Integer retryDelayFactor;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime startDate;

  /**
   * The current status of a task.
   */
  public enum StatusEnum {
    CREATED("CREATED"),
    
    STARTED("STARTED"),
    
    FAILED("FAILED"),
    
    CANCELLED("CANCELLED"),
    
    COMPLETED("COMPLETED");

    private final String value;

    StatusEnum(String value) {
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
    public static StatusEnum fromValue(String value) {
      for (StatusEnum b : StatusEnum.values()) {
        if (b.value.equals(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private StatusEnum status;

  private @Nullable Integer taskNumber;

  private @Nullable String title;

  private @Nullable Long retryDelayMillis;

  private @Nullable com.bytechef.platform.configuration.web.rest.model.WorkflowTaskModel workflowTask;

  private @Nullable String type;

  private List<@Valid TaskExecutionModel> children = new ArrayList<>();

  private List<List<@Valid TaskExecutionModel>> iterations = new ArrayList<>();

  private @Nullable JobModel childJob;

  private @Nullable Integer childCount;

  private List<@Valid ClusterElementCallModel> clusterElementCalls = new ArrayList<>();

  private List<@Valid ClusterElementCallRecordModel> clusterElementCallRecords = new ArrayList<>();

  public TaskExecutionModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public TaskExecutionModel(String jobId, Integer priority, OffsetDateTime startDate, StatusEnum status) {
    this.jobId = jobId;
    this.priority = priority;
    this.startDate = startDate;
    this.status = status;
  }

  public TaskExecutionModel createdBy(@Nullable String createdBy) {
    this.createdBy = createdBy;
    return this;
  }

  /**
   * The created by.
   * @return createdBy
   */
  
  @Schema(name = "createdBy", accessMode = Schema.AccessMode.READ_ONLY, description = "The created by.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("createdBy")
  public @Nullable String getCreatedBy() {
    return createdBy;
  }

  @JsonProperty("createdBy")
  public void setCreatedBy(@Nullable String createdBy) {
    this.createdBy = createdBy;
  }

  public TaskExecutionModel createdDate(@Nullable OffsetDateTime createdDate) {
    this.createdDate = createdDate;
    return this;
  }

  /**
   * The created date.
   * @return createdDate
   */
  @Valid 
  @Schema(name = "createdDate", accessMode = Schema.AccessMode.READ_ONLY, description = "The created date.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("createdDate")
  public @Nullable OffsetDateTime getCreatedDate() {
    return createdDate;
  }

  @JsonProperty("createdDate")
  public void setCreatedDate(@Nullable OffsetDateTime createdDate) {
    this.createdDate = createdDate;
  }

  public TaskExecutionModel endDate(@Nullable OffsetDateTime endDate) {
    this.endDate = endDate;
    return this;
  }

  /**
   * The time when a task instance ended (CANCELLED, FAILED, COMPLETED).
   * @return endDate
   */
  @Valid 
  @Schema(name = "endDate", accessMode = Schema.AccessMode.READ_ONLY, description = "The time when a task instance ended (CANCELLED, FAILED, COMPLETED).", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("endDate")
  public @Nullable OffsetDateTime getEndDate() {
    return endDate;
  }

  @JsonProperty("endDate")
  public void setEndDate(@Nullable OffsetDateTime endDate) {
    this.endDate = endDate;
  }

  public TaskExecutionModel error(@Nullable ExecutionErrorModel error) {
    this.error = error;
    return this;
  }

  /**
   * Get error
   * @return error
   */
  @Valid 
  @Schema(name = "error", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("error")
  public @Nullable ExecutionErrorModel getError() {
    return error;
  }

  @JsonProperty("error")
  public void setError(@Nullable ExecutionErrorModel error) {
    this.error = error;
  }

  public TaskExecutionModel executionTime(@Nullable Long executionTime) {
    this.executionTime = executionTime;
    return this;
  }

  /**
   * The total time in ms for a task to execute (excluding wait time of the task in transit). i.e. actual execution time on a worker node.
   * @return executionTime
   */
  
  @Schema(name = "executionTime", accessMode = Schema.AccessMode.READ_ONLY, description = "The total time in ms for a task to execute (excluding wait time of the task in transit). i.e. actual execution time on a worker node.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("executionTime")
  public @Nullable Long getExecutionTime() {
    return executionTime;
  }

  @JsonProperty("executionTime")
  public void setExecutionTime(@Nullable Long executionTime) {
    this.executionTime = executionTime;
  }

  public TaskExecutionModel icon(@Nullable String icon) {
    this.icon = icon;
    return this;
  }

  /**
   * The icon of the task.
   * @return icon
   */
  
  @Schema(name = "icon", accessMode = Schema.AccessMode.READ_ONLY, description = "The icon of the task.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("icon")
  public @Nullable String getIcon() {
    return icon;
  }

  @JsonProperty("icon")
  public void setIcon(@Nullable String icon) {
    this.icon = icon;
  }

  public TaskExecutionModel id(@Nullable String id) {
    this.id = id;
    return this;
  }

  /**
   * The id of a task execution.
   * @return id
   */
  
  @Schema(name = "id", accessMode = Schema.AccessMode.READ_ONLY, description = "The id of a task execution.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("id")
  public @Nullable String getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(@Nullable String id) {
    this.id = id;
  }

  public TaskExecutionModel idempotencyKey(@Nullable String idempotencyKey) {
    this.idempotencyKey = idempotencyKey;
    return this;
  }

  /**
   * The key that stays the same when the step is retried or the run is restarted.
   * @return idempotencyKey
   */
  
  @Schema(name = "idempotencyKey", accessMode = Schema.AccessMode.READ_ONLY, description = "The key that stays the same when the step is retried or the run is restarted.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("idempotencyKey")
  public @Nullable String getIdempotencyKey() {
    return idempotencyKey;
  }

  @JsonProperty("idempotencyKey")
  public void setIdempotencyKey(@Nullable String idempotencyKey) {
    this.idempotencyKey = idempotencyKey;
  }

  public TaskExecutionModel input(Map<String, Object> input) {
    this.input = input;
    return this;
  }

  public TaskExecutionModel putInputItem(String key, Object inputItem) {
    if (this.input == null) {
      this.input = new HashMap<>();
    }
    this.input.put(key, inputItem);
    return this;
  }

  /**
   * The input parameters for a task.
   * @return input
   */
  
  @Schema(name = "input", accessMode = Schema.AccessMode.READ_ONLY, description = "The input parameters for a task.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("input")
  public Map<String, Object> getInput() {
    return input;
  }

  @JsonProperty("input")
  public void setInput(Map<String, Object> input) {
    this.input = input;
  }

  public TaskExecutionModel jobId(String jobId) {
    this.jobId = jobId;
    return this;
  }

  /**
   * The id of a job for which a task belongs to.
   * @return jobId
   */
  
  @Schema(name = "jobId", accessMode = Schema.AccessMode.READ_ONLY, description = "The id of a job for which a task belongs to.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("jobId")
  public String getJobId() {
    return jobId;
  }

  @JsonProperty("jobId")
  public void setJobId(String jobId) {
    this.jobId = jobId;
  }

  public TaskExecutionModel lastModifiedBy(@Nullable String lastModifiedBy) {
    this.lastModifiedBy = lastModifiedBy;
    return this;
  }

  /**
   * The last modified by.
   * @return lastModifiedBy
   */
  
  @Schema(name = "lastModifiedBy", accessMode = Schema.AccessMode.READ_ONLY, description = "The last modified by.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastModifiedBy")
  public @Nullable String getLastModifiedBy() {
    return lastModifiedBy;
  }

  @JsonProperty("lastModifiedBy")
  public void setLastModifiedBy(@Nullable String lastModifiedBy) {
    this.lastModifiedBy = lastModifiedBy;
  }

  public TaskExecutionModel lastModifiedDate(@Nullable OffsetDateTime lastModifiedDate) {
    this.lastModifiedDate = lastModifiedDate;
    return this;
  }

  /**
   * The last modified date.
   * @return lastModifiedDate
   */
  @Valid 
  @Schema(name = "lastModifiedDate", accessMode = Schema.AccessMode.READ_ONLY, description = "The last modified date.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastModifiedDate")
  public @Nullable OffsetDateTime getLastModifiedDate() {
    return lastModifiedDate;
  }

  @JsonProperty("lastModifiedDate")
  public void setLastModifiedDate(@Nullable OffsetDateTime lastModifiedDate) {
    this.lastModifiedDate = lastModifiedDate;
  }

  public TaskExecutionModel maxRetries(@Nullable Integer maxRetries) {
    this.maxRetries = maxRetries;
    return this;
  }

  /**
   * The maximum number of times that a task may retry.
   * @return maxRetries
   */
  
  @Schema(name = "maxRetries", accessMode = Schema.AccessMode.READ_ONLY, description = "The maximum number of times that a task may retry.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("maxRetries")
  public @Nullable Integer getMaxRetries() {
    return maxRetries;
  }

  @JsonProperty("maxRetries")
  public void setMaxRetries(@Nullable Integer maxRetries) {
    this.maxRetries = maxRetries;
  }

  public TaskExecutionModel output(@Nullable Object output) {
    this.output = output;
    return this;
  }

  /**
   * The result output generated by the task handler which executed a task.
   * @return output
   */
  
  @Schema(name = "output", accessMode = Schema.AccessMode.READ_ONLY, description = "The result output generated by the task handler which executed a task.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("output")
  public @Nullable Object getOutput() {
    return output;
  }

  @JsonProperty("output")
  public void setOutput(@Nullable Object output) {
    this.output = output;
  }

  public TaskExecutionModel parentId(@Nullable String parentId) {
    this.parentId = parentId;
    return this;
  }

  /**
   * The id of the parent task, if this is a sub-task.
   * @return parentId
   */
  
  @Schema(name = "parentId", accessMode = Schema.AccessMode.READ_ONLY, description = "The id of the parent task, if this is a sub-task.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("parentId")
  public @Nullable String getParentId() {
    return parentId;
  }

  @JsonProperty("parentId")
  public void setParentId(@Nullable String parentId) {
    this.parentId = parentId;
  }

  public TaskExecutionModel priority(Integer priority) {
    this.priority = priority;
    return this;
  }

  /**
   * The priority value.
   * @return priority
   */
  
  @Schema(name = "priority", accessMode = Schema.AccessMode.READ_ONLY, description = "The priority value.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("priority")
  public Integer getPriority() {
    return priority;
  }

  @JsonProperty("priority")
  public void setPriority(Integer priority) {
    this.priority = priority;
  }

  public TaskExecutionModel progress(@Nullable Integer progress) {
    this.progress = progress;
    return this;
  }

  /**
   * The current progress value, a number between 0 and 100.
   * @return progress
   */
  
  @Schema(name = "progress", accessMode = Schema.AccessMode.READ_ONLY, description = "The current progress value, a number between 0 and 100.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("progress")
  public @Nullable Integer getProgress() {
    return progress;
  }

  @JsonProperty("progress")
  public void setProgress(@Nullable Integer progress) {
    this.progress = progress;
  }

  public TaskExecutionModel retryAttempts(@Nullable Integer retryAttempts) {
    this.retryAttempts = retryAttempts;
    return this;
  }

  /**
   * The number of times that a task has been retried.
   * @return retryAttempts
   */
  
  @Schema(name = "retryAttempts", accessMode = Schema.AccessMode.READ_ONLY, description = "The number of times that a task has been retried.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("retryAttempts")
  public @Nullable Integer getRetryAttempts() {
    return retryAttempts;
  }

  @JsonProperty("retryAttempts")
  public void setRetryAttempts(@Nullable Integer retryAttempts) {
    this.retryAttempts = retryAttempts;
  }

  public TaskExecutionModel retryDelay(@Nullable String retryDelay) {
    this.retryDelay = retryDelay;
    return this;
  }

  /**
   * The delay to introduce between each retry. Values are to be specified using the ISO-8601 format (excluding the PT prefix). e.g. 10s (ten seconds), 1m (one minute) etc.
   * @return retryDelay
   */
  
  @Schema(name = "retryDelay", accessMode = Schema.AccessMode.READ_ONLY, description = "The delay to introduce between each retry. Values are to be specified using the ISO-8601 format (excluding the PT prefix). e.g. 10s (ten seconds), 1m (one minute) etc.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("retryDelay")
  public @Nullable String getRetryDelay() {
    return retryDelay;
  }

  @JsonProperty("retryDelay")
  public void setRetryDelay(@Nullable String retryDelay) {
    this.retryDelay = retryDelay;
  }

  public TaskExecutionModel retryDelayFactor(@Nullable Integer retryDelayFactor) {
    this.retryDelayFactor = retryDelayFactor;
    return this;
  }

  /**
   * The factor to use in order to calculate the actual delay time between each successive retry -- multiplying by the value of the retryDelay.
   * @return retryDelayFactor
   */
  
  @Schema(name = "retryDelayFactor", accessMode = Schema.AccessMode.READ_ONLY, description = "The factor to use in order to calculate the actual delay time between each successive retry -- multiplying by the value of the retryDelay.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("retryDelayFactor")
  public @Nullable Integer getRetryDelayFactor() {
    return retryDelayFactor;
  }

  @JsonProperty("retryDelayFactor")
  public void setRetryDelayFactor(@Nullable Integer retryDelayFactor) {
    this.retryDelayFactor = retryDelayFactor;
  }

  public TaskExecutionModel startDate(OffsetDateTime startDate) {
    this.startDate = startDate;
    return this;
  }

  /**
   * The time when a task instance was started.
   * @return startDate
   */
  @Valid 
  @Schema(name = "startDate", accessMode = Schema.AccessMode.READ_ONLY, description = "The time when a task instance was started.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("startDate")
  public OffsetDateTime getStartDate() {
    return startDate;
  }

  @JsonProperty("startDate")
  public void setStartDate(OffsetDateTime startDate) {
    this.startDate = startDate;
  }

  public TaskExecutionModel status(StatusEnum status) {
    this.status = status;
    return this;
  }

  /**
   * The current status of a task.
   * @return status
   */
  
  @Schema(name = "status", accessMode = Schema.AccessMode.READ_ONLY, description = "The current status of a task.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("status")
  public StatusEnum getStatus() {
    return status;
  }

  @JsonProperty("status")
  public void setStatus(StatusEnum status) {
    this.status = status;
  }

  public TaskExecutionModel taskNumber(@Nullable Integer taskNumber) {
    this.taskNumber = taskNumber;
    return this;
  }

  /**
   * The numeric order of the task in the workflow.
   * @return taskNumber
   */
  
  @Schema(name = "taskNumber", accessMode = Schema.AccessMode.READ_ONLY, description = "The numeric order of the task in the workflow.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("taskNumber")
  public @Nullable Integer getTaskNumber() {
    return taskNumber;
  }

  @JsonProperty("taskNumber")
  public void setTaskNumber(@Nullable Integer taskNumber) {
    this.taskNumber = taskNumber;
  }

  public TaskExecutionModel title(@Nullable String title) {
    this.title = title;
    return this;
  }

  /**
   * The title of the task.
   * @return title
   */
  
  @Schema(name = "title", accessMode = Schema.AccessMode.READ_ONLY, description = "The title of the task.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("title")
  public @Nullable String getTitle() {
    return title;
  }

  @JsonProperty("title")
  public void setTitle(@Nullable String title) {
    this.title = title;
  }

  public TaskExecutionModel retryDelayMillis(@Nullable Long retryDelayMillis) {
    this.retryDelayMillis = retryDelayMillis;
    return this;
  }

  /**
   * The calculated retry delay. i.e. delay * retryAttempts * retryDelayFactor.
   * @return retryDelayMillis
   */
  
  @Schema(name = "retryDelayMillis", accessMode = Schema.AccessMode.READ_ONLY, description = "The calculated retry delay. i.e. delay * retryAttempts * retryDelayFactor.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("retryDelayMillis")
  public @Nullable Long getRetryDelayMillis() {
    return retryDelayMillis;
  }

  @JsonProperty("retryDelayMillis")
  public void setRetryDelayMillis(@Nullable Long retryDelayMillis) {
    this.retryDelayMillis = retryDelayMillis;
  }

  public TaskExecutionModel workflowTask(@Nullable com.bytechef.platform.configuration.web.rest.model.WorkflowTaskModel workflowTask) {
    this.workflowTask = workflowTask;
    return this;
  }

  /**
   * Get workflowTask
   * @return workflowTask
   */
  @Valid 
  @Schema(name = "workflowTask", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflowTask")
  public @Nullable com.bytechef.platform.configuration.web.rest.model.WorkflowTaskModel getWorkflowTask() {
    return workflowTask;
  }

  @JsonProperty("workflowTask")
  public void setWorkflowTask(@Nullable com.bytechef.platform.configuration.web.rest.model.WorkflowTaskModel workflowTask) {
    this.workflowTask = workflowTask;
  }

  public TaskExecutionModel type(@Nullable String type) {
    this.type = type;
    return this;
  }

  /**
   * The type of the task.
   * @return type
   */
  
  @Schema(name = "type", accessMode = Schema.AccessMode.READ_ONLY, description = "The type of the task.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("type")
  public @Nullable String getType() {
    return type;
  }

  @JsonProperty("type")
  public void setType(@Nullable String type) {
    this.type = type;
  }

  public TaskExecutionModel children(List<@Valid TaskExecutionModel> children) {
    this.children = children;
    return this;
  }

  public TaskExecutionModel addChildrenItem(TaskExecutionModel childrenItem) {
    if (this.children == null) {
      this.children = new ArrayList<>();
    }
    this.children.add(childrenItem);
    return this;
  }

  /**
   * Get children
   * @return children
   */
  
  @Schema(name = "children", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("children")
  public List<@Valid TaskExecutionModel> getChildren() {
    return children;
  }

  @JsonProperty("children")
  public void setChildren(List<@Valid TaskExecutionModel> children) {
    this.children = children;
  }

  public TaskExecutionModel iterations(List<List<@Valid TaskExecutionModel>> iterations) {
    this.iterations = iterations;
    return this;
  }

  public TaskExecutionModel addIterationsItem(List<@Valid TaskExecutionModel> iterationsItem) {
    if (this.iterations == null) {
      this.iterations = new ArrayList<>();
    }
    this.iterations.add(iterationsItem);
    return this;
  }

  /**
   * Get iterations
   * @return iterations
   */
  
  @Schema(name = "iterations", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("iterations")
  public List<List<@Valid TaskExecutionModel>> getIterations() {
    return iterations;
  }

  @JsonProperty("iterations")
  public void setIterations(List<List<@Valid TaskExecutionModel>> iterations) {
    this.iterations = iterations;
  }

  public TaskExecutionModel childJob(@Nullable JobModel childJob) {
    this.childJob = childJob;
    return this;
  }

  /**
   * Get childJob
   * @return childJob
   */
  @Valid 
  @Schema(name = "childJob", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("childJob")
  public @Nullable JobModel getChildJob() {
    return childJob;
  }

  @JsonProperty("childJob")
  public void setChildJob(@Nullable JobModel childJob) {
    this.childJob = childJob;
  }

  public TaskExecutionModel childCount(@Nullable Integer childCount) {
    this.childCount = childCount;
    return this;
  }

  /**
   * The number of entries the task execution expands to: its direct children, its iterations for a loop, or its two branches for an on-error task, and 0 when it has no children. Set only on the task executions of a lazily loaded workflow execution and of a children page.
   * @return childCount
   */
  
  @Schema(name = "childCount", accessMode = Schema.AccessMode.READ_ONLY, description = "The number of entries the task execution expands to: its direct children, its iterations for a loop, or its two branches for an on-error task, and 0 when it has no children. Set only on the task executions of a lazily loaded workflow execution and of a children page.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("childCount")
  public @Nullable Integer getChildCount() {
    return childCount;
  }

  @JsonProperty("childCount")
  public void setChildCount(@Nullable Integer childCount) {
    this.childCount = childCount;
  }

  public TaskExecutionModel clusterElementCalls(List<@Valid ClusterElementCallModel> clusterElementCalls) {
    this.clusterElementCalls = clusterElementCalls;
    return this;
  }

  public TaskExecutionModel addClusterElementCallsItem(ClusterElementCallModel clusterElementCallsItem) {
    if (this.clusterElementCalls == null) {
      this.clusterElementCalls = new ArrayList<>();
    }
    this.clusterElementCalls.add(clusterElementCallsItem);
    return this;
  }

  /**
   * The calls the task made to the cluster elements it chooses to call, such as an AI agent's tools.
   * @return clusterElementCalls
   */
  
  @Schema(name = "clusterElementCalls", accessMode = Schema.AccessMode.READ_ONLY, description = "The calls the task made to the cluster elements it chooses to call, such as an AI agent's tools.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("clusterElementCalls")
  public List<@Valid ClusterElementCallModel> getClusterElementCalls() {
    return clusterElementCalls;
  }

  @JsonProperty("clusterElementCalls")
  public void setClusterElementCalls(List<@Valid ClusterElementCallModel> clusterElementCalls) {
    this.clusterElementCalls = clusterElementCalls;
  }

  public TaskExecutionModel clusterElementCallRecords(List<@Valid ClusterElementCallRecordModel> clusterElementCallRecords) {
    this.clusterElementCallRecords = clusterElementCallRecords;
    return this;
  }

  public TaskExecutionModel addClusterElementCallRecordsItem(ClusterElementCallRecordModel clusterElementCallRecordsItem) {
    if (this.clusterElementCallRecords == null) {
      this.clusterElementCallRecords = new ArrayList<>();
    }
    this.clusterElementCallRecords.add(clusterElementCallRecordsItem);
    return this;
  }

  /**
   * The individual calls the task made to the cluster elements it chooses to call, in call order.
   * @return clusterElementCallRecords
   */
  
  @Schema(name = "clusterElementCallRecords", accessMode = Schema.AccessMode.READ_ONLY, description = "The individual calls the task made to the cluster elements it chooses to call, in call order.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("clusterElementCallRecords")
  public List<@Valid ClusterElementCallRecordModel> getClusterElementCallRecords() {
    return clusterElementCallRecords;
  }

  @JsonProperty("clusterElementCallRecords")
  public void setClusterElementCallRecords(List<@Valid ClusterElementCallRecordModel> clusterElementCallRecords) {
    this.clusterElementCallRecords = clusterElementCallRecords;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    TaskExecutionModel taskExecution = (TaskExecutionModel) o;
    return Objects.equals(this.createdBy, taskExecution.createdBy) &&
        Objects.equals(this.createdDate, taskExecution.createdDate) &&
        Objects.equals(this.endDate, taskExecution.endDate) &&
        Objects.equals(this.error, taskExecution.error) &&
        Objects.equals(this.executionTime, taskExecution.executionTime) &&
        Objects.equals(this.icon, taskExecution.icon) &&
        Objects.equals(this.id, taskExecution.id) &&
        Objects.equals(this.idempotencyKey, taskExecution.idempotencyKey) &&
        Objects.equals(this.input, taskExecution.input) &&
        Objects.equals(this.jobId, taskExecution.jobId) &&
        Objects.equals(this.lastModifiedBy, taskExecution.lastModifiedBy) &&
        Objects.equals(this.lastModifiedDate, taskExecution.lastModifiedDate) &&
        Objects.equals(this.maxRetries, taskExecution.maxRetries) &&
        Objects.equals(this.output, taskExecution.output) &&
        Objects.equals(this.parentId, taskExecution.parentId) &&
        Objects.equals(this.priority, taskExecution.priority) &&
        Objects.equals(this.progress, taskExecution.progress) &&
        Objects.equals(this.retryAttempts, taskExecution.retryAttempts) &&
        Objects.equals(this.retryDelay, taskExecution.retryDelay) &&
        Objects.equals(this.retryDelayFactor, taskExecution.retryDelayFactor) &&
        Objects.equals(this.startDate, taskExecution.startDate) &&
        Objects.equals(this.status, taskExecution.status) &&
        Objects.equals(this.taskNumber, taskExecution.taskNumber) &&
        Objects.equals(this.title, taskExecution.title) &&
        Objects.equals(this.retryDelayMillis, taskExecution.retryDelayMillis) &&
        Objects.equals(this.workflowTask, taskExecution.workflowTask) &&
        Objects.equals(this.type, taskExecution.type) &&
        Objects.equals(this.children, taskExecution.children) &&
        Objects.equals(this.iterations, taskExecution.iterations) &&
        Objects.equals(this.childJob, taskExecution.childJob) &&
        Objects.equals(this.childCount, taskExecution.childCount) &&
        Objects.equals(this.clusterElementCalls, taskExecution.clusterElementCalls) &&
        Objects.equals(this.clusterElementCallRecords, taskExecution.clusterElementCallRecords);
  }

  @Override
  public int hashCode() {
    return Objects.hash(createdBy, createdDate, endDate, error, executionTime, icon, id, idempotencyKey, input, jobId, lastModifiedBy, lastModifiedDate, maxRetries, output, parentId, priority, progress, retryAttempts, retryDelay, retryDelayFactor, startDate, status, taskNumber, title, retryDelayMillis, workflowTask, type, children, iterations, childJob, childCount, clusterElementCalls, clusterElementCallRecords);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class TaskExecutionModel {\n");
    sb.append("    createdBy: ").append(toIndentedString(createdBy)).append("\n");
    sb.append("    createdDate: ").append(toIndentedString(createdDate)).append("\n");
    sb.append("    endDate: ").append(toIndentedString(endDate)).append("\n");
    sb.append("    error: ").append(toIndentedString(error)).append("\n");
    sb.append("    executionTime: ").append(toIndentedString(executionTime)).append("\n");
    sb.append("    icon: ").append(toIndentedString(icon)).append("\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    idempotencyKey: ").append(toIndentedString(idempotencyKey)).append("\n");
    sb.append("    input: ").append(toIndentedString(input)).append("\n");
    sb.append("    jobId: ").append(toIndentedString(jobId)).append("\n");
    sb.append("    lastModifiedBy: ").append(toIndentedString(lastModifiedBy)).append("\n");
    sb.append("    lastModifiedDate: ").append(toIndentedString(lastModifiedDate)).append("\n");
    sb.append("    maxRetries: ").append(toIndentedString(maxRetries)).append("\n");
    sb.append("    output: ").append(toIndentedString(output)).append("\n");
    sb.append("    parentId: ").append(toIndentedString(parentId)).append("\n");
    sb.append("    priority: ").append(toIndentedString(priority)).append("\n");
    sb.append("    progress: ").append(toIndentedString(progress)).append("\n");
    sb.append("    retryAttempts: ").append(toIndentedString(retryAttempts)).append("\n");
    sb.append("    retryDelay: ").append(toIndentedString(retryDelay)).append("\n");
    sb.append("    retryDelayFactor: ").append(toIndentedString(retryDelayFactor)).append("\n");
    sb.append("    startDate: ").append(toIndentedString(startDate)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    taskNumber: ").append(toIndentedString(taskNumber)).append("\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    retryDelayMillis: ").append(toIndentedString(retryDelayMillis)).append("\n");
    sb.append("    workflowTask: ").append(toIndentedString(workflowTask)).append("\n");
    sb.append("    type: ").append(toIndentedString(type)).append("\n");
    sb.append("    children: ").append(toIndentedString(children)).append("\n");
    sb.append("    iterations: ").append(toIndentedString(iterations)).append("\n");
    sb.append("    childJob: ").append(toIndentedString(childJob)).append("\n");
    sb.append("    childCount: ").append(toIndentedString(childCount)).append("\n");
    sb.append("    clusterElementCalls: ").append(toIndentedString(clusterElementCalls)).append("\n");
    sb.append("    clusterElementCallRecords: ").append(toIndentedString(clusterElementCallRecords)).append("\n");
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

