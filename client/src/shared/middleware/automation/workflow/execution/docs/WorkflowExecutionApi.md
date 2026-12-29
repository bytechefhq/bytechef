# WorkflowExecutionApi

All URIs are relative to */api/automation/internal*

| Method | HTTP request | Description |
|------------- | ------------- | -------------|
| [**getTriggerExecutionWorkflowExecution**](WorkflowExecutionApi.md#gettriggerexecutionworkflowexecution) | **GET** /workflow-executions/trigger-executions/{triggerExecutionId} | Get a trigger execution\&#39;s workflow execution |
| [**getWorkflowExecution**](WorkflowExecutionApi.md#getworkflowexecution) | **GET** /workflow-executions/{id} | Get workflow executions by id |
| [**getWorkflowExecutionTaskExecution**](WorkflowExecutionApi.md#getworkflowexecutiontaskexecution) | **GET** /workflow-executions/{id}/task-executions/{taskExecutionId} | Get a task execution by id |
| [**getWorkflowExecutionTaskExecutionChildren**](WorkflowExecutionApi.md#getworkflowexecutiontaskexecutionchildren) | **GET** /workflow-executions/{id}/task-executions/{taskExecutionId}/children | Get a page of task execution children |
| [**getWorkflowExecutionsPage**](WorkflowExecutionApi.md#getworkflowexecutionspage) | **GET** /workspaces/{id}/workflow-executions | Get project workflow executions |



## getTriggerExecutionWorkflowExecution

> WorkflowExecution getTriggerExecutionWorkflowExecution(triggerExecutionId)

Get a trigger execution\&#39;s workflow execution

Get the execution view of a trigger execution that produced no job, such as a failed webhook or poll.

### Example

```ts
import {
  Configuration,
  WorkflowExecutionApi,
} from '';
import type { GetTriggerExecutionWorkflowExecutionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new WorkflowExecutionApi();

  const body = {
    // number | The id of a trigger execution.
    triggerExecutionId: 789,
  } satisfies GetTriggerExecutionWorkflowExecutionRequest;

  try {
    const data = await api.getTriggerExecutionWorkflowExecution(body);
    console.log(data);
  } catch (error) {
    console.error(error);
  }
}

// Run the test
example().catch(console.error);
```

### Parameters


| Name | Type | Description  | Notes |
|------------- | ------------- | ------------- | -------------|
| **triggerExecutionId** | `number` | The id of a trigger execution. | [Defaults to `undefined`] |

### Return type

[**WorkflowExecution**](WorkflowExecution.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The execution object, without a job. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getWorkflowExecution

> WorkflowExecution getWorkflowExecution(id, lazy)

Get workflow executions by id

Get workflow executions by id.

### Example

```ts
import {
  Configuration,
  WorkflowExecutionApi,
} from '';
import type { GetWorkflowExecutionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new WorkflowExecutionApi();

  const body = {
    // number | The id of an execution.
    id: 789,
    // boolean | Whether to return only the top-level task executions, with their child counts, the focus path and the latest-attempt task execution count. Child jobs of subflow tasks are returned without their task executions. (optional)
    lazy: true,
  } satisfies GetWorkflowExecutionRequest;

  try {
    const data = await api.getWorkflowExecution(body);
    console.log(data);
  } catch (error) {
    console.error(error);
  }
}

// Run the test
example().catch(console.error);
```

### Parameters


| Name | Type | Description  | Notes |
|------------- | ------------- | ------------- | -------------|
| **id** | `number` | The id of an execution. | [Defaults to `undefined`] |
| **lazy** | `boolean` | Whether to return only the top-level task executions, with their child counts, the focus path and the latest-attempt task execution count. Child jobs of subflow tasks are returned without their task executions. | [Optional] [Defaults to `false`] |

### Return type

[**WorkflowExecution**](WorkflowExecution.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The execution object. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getWorkflowExecutionTaskExecution

> TaskExecution getWorkflowExecutionTaskExecution(id, taskExecutionId)

Get a task execution by id

Get a single task execution\&#39;s input and output by id.

### Example

```ts
import {
  Configuration,
  WorkflowExecutionApi,
} from '';
import type { GetWorkflowExecutionTaskExecutionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new WorkflowExecutionApi();

  const body = {
    // number | The id of an execution.
    id: 789,
    // number | The id of a task execution.
    taskExecutionId: 789,
  } satisfies GetWorkflowExecutionTaskExecutionRequest;

  try {
    const data = await api.getWorkflowExecutionTaskExecution(body);
    console.log(data);
  } catch (error) {
    console.error(error);
  }
}

// Run the test
example().catch(console.error);
```

### Parameters


| Name | Type | Description  | Notes |
|------------- | ------------- | ------------- | -------------|
| **id** | `number` | The id of an execution. | [Defaults to `undefined`] |
| **taskExecutionId** | `number` | The id of a task execution. | [Defaults to `undefined`] |

### Return type

[**TaskExecution**](TaskExecution.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The task execution object. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getWorkflowExecutionTaskExecutionChildren

> TaskExecutionChildrenPage getWorkflowExecutionTaskExecutionChildren(id, taskExecutionId, pageNumber, pageSize)

Get a page of task execution children

Get a page of the children of a task execution of the execution or of one of its subflow jobs. A loop returns whole iterations, an on-error task returns its two branches on a single page.

### Example

```ts
import {
  Configuration,
  WorkflowExecutionApi,
} from '';
import type { GetWorkflowExecutionTaskExecutionChildrenRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new WorkflowExecutionApi();

  const body = {
    // number | The id of an execution.
    id: 789,
    // number | The id of a task execution.
    taskExecutionId: 789,
    // number | The zero-based number of the page to return. (optional)
    pageNumber: 56,
    // number | The number of children or loop iterations per page, from 1 to 200. An on-error task returns both of its branches on page 0 whatever the page size. (optional)
    pageSize: 56,
  } satisfies GetWorkflowExecutionTaskExecutionChildrenRequest;

  try {
    const data = await api.getWorkflowExecutionTaskExecutionChildren(body);
    console.log(data);
  } catch (error) {
    console.error(error);
  }
}

// Run the test
example().catch(console.error);
```

### Parameters


| Name | Type | Description  | Notes |
|------------- | ------------- | ------------- | -------------|
| **id** | `number` | The id of an execution. | [Defaults to `undefined`] |
| **taskExecutionId** | `number` | The id of a task execution. | [Defaults to `undefined`] |
| **pageNumber** | `number` | The zero-based number of the page to return. | [Optional] [Defaults to `0`] |
| **pageSize** | `number` | The number of children or loop iterations per page, from 1 to 200. An on-error task returns both of its branches on page 0 whatever the page size. | [Optional] [Defaults to `50`] |

### Return type

[**TaskExecutionChildrenPage**](TaskExecutionChildrenPage.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The page of task execution children. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getWorkflowExecutionsPage

> Page getWorkflowExecutionsPage(id, embedded, environmentId, source, jobStatus, jobStartDate, jobEndDate, projectId, projectDeploymentId, connectedUserId, workflowId, projectVersion, pageNumber)

Get project workflow executions

Get project workflow executions.

### Example

```ts
import {
  Configuration,
  WorkflowExecutionApi,
} from '';
import type { GetWorkflowExecutionsPageRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new WorkflowExecutionApi();

  const body = {
    // number | The id of a workspace.
    id: 789,
    // boolean | If embedded automation workflows executions should be filtered. (optional)
    embedded: true,
    // number | The id of an environment. (optional)
    environmentId: 789,
    // 'ANY' | 'PROJECT_DEPLOYMENT' | 'MCP_SERVER' | 'A2A_SERVER' | 'API_COLLECTION' | Where the executed workflows are exposed. PROJECT_DEPLOYMENT returns executions of project deployments; MCP_SERVER, A2A_SERVER and API_COLLECTION return executions of the deployments an MCP server, an A2A server or an API collection created for its project; ANY returns all of them. (optional)
    source: source_example,
    // 'CREATED' | 'STARTED' | 'STOPPED' | 'CANCELLED' | 'FAILED' | 'COMPLETED' | 'PAYMENT_REQUIRED' | 'WAITING' | The status of an executed job (optional)
    jobStatus: jobStatus_example,
    // Date | The start date of a job. (optional)
    jobStartDate: 2013-10-20T19:20:30+01:00,
    // Date | The end date of a job. (optional)
    jobEndDate: 2013-10-20T19:20:30+01:00,
    // number | The id of a project. (optional)
    projectId: 789,
    // number | The id of a project deployment. (optional)
    projectDeploymentId: 789,
    // number | The id of a connected user. Restricts embedded executions to those of the connected user\'s automation workflows, copied into the connected user\'s project or referenced from a catalog project. (optional)
    connectedUserId: 789,
    // string | The id of a workflow. Executions of every version of the workflow are matched unless projectVersion is set. (optional)
    workflowId: workflowId_example,
    // number | The project version the workflow executions ran. Only applies together with workflowId. (optional)
    projectVersion: 56,
    // number | The number of the page to return. (optional)
    pageNumber: 56,
  } satisfies GetWorkflowExecutionsPageRequest;

  try {
    const data = await api.getWorkflowExecutionsPage(body);
    console.log(data);
  } catch (error) {
    console.error(error);
  }
}

// Run the test
example().catch(console.error);
```

### Parameters


| Name | Type | Description  | Notes |
|------------- | ------------- | ------------- | -------------|
| **id** | `number` | The id of a workspace. | [Defaults to `undefined`] |
| **embedded** | `boolean` | If embedded automation workflows executions should be filtered. | [Optional] [Defaults to `undefined`] |
| **environmentId** | `number` | The id of an environment. | [Optional] [Defaults to `undefined`] |
| **source** | `ANY`, `PROJECT_DEPLOYMENT`, `MCP_SERVER`, `A2A_SERVER`, `API_COLLECTION` | Where the executed workflows are exposed. PROJECT_DEPLOYMENT returns executions of project deployments; MCP_SERVER, A2A_SERVER and API_COLLECTION return executions of the deployments an MCP server, an A2A server or an API collection created for its project; ANY returns all of them. | [Optional] [Defaults to `&#39;PROJECT_DEPLOYMENT&#39;`] [Enum: ANY, PROJECT_DEPLOYMENT, MCP_SERVER, A2A_SERVER, API_COLLECTION] |
| **jobStatus** | `CREATED`, `STARTED`, `STOPPED`, `CANCELLED`, `FAILED`, `COMPLETED`, `PAYMENT_REQUIRED`, `WAITING` | The status of an executed job | [Optional] [Defaults to `undefined`] [Enum: CREATED, STARTED, STOPPED, CANCELLED, FAILED, COMPLETED, PAYMENT_REQUIRED, WAITING] |
| **jobStartDate** | `Date` | The start date of a job. | [Optional] [Defaults to `undefined`] |
| **jobEndDate** | `Date` | The end date of a job. | [Optional] [Defaults to `undefined`] |
| **projectId** | `number` | The id of a project. | [Optional] [Defaults to `undefined`] |
| **projectDeploymentId** | `number` | The id of a project deployment. | [Optional] [Defaults to `undefined`] |
| **connectedUserId** | `number` | The id of a connected user. Restricts embedded executions to those of the connected user\&#39;s automation workflows, copied into the connected user\&#39;s project or referenced from a catalog project. | [Optional] [Defaults to `undefined`] |
| **workflowId** | `string` | The id of a workflow. Executions of every version of the workflow are matched unless projectVersion is set. | [Optional] [Defaults to `undefined`] |
| **projectVersion** | `number` | The project version the workflow executions ran. Only applies together with workflowId. | [Optional] [Defaults to `undefined`] |
| **pageNumber** | `number` | The number of the page to return. | [Optional] [Defaults to `0`] |

### Return type

[**Page**](Page.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The page of workflow executions. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)

