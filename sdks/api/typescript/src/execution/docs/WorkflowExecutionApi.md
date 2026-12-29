# WorkflowExecutionApi

All URIs are relative to */api/embedded/v1*

| Method | HTTP request | Description |
|------------- | ------------- | -------------|
| [**getWorkflowExecution**](WorkflowExecutionApi.md#getworkflowexecution) | **GET** /{externalUserId}/workflow-executions/{id} | Get a workflow execution by id |
| [**getWorkflowExecutionsPage**](WorkflowExecutionApi.md#getworkflowexecutionspage) | **GET** /{externalUserId}/workflow-executions | Get workflow executions |
| [**restartWorkflowExecution**](WorkflowExecutionApi.md#restartworkflowexecution) | **POST** /{externalUserId}/workflow-executions/{id}/restart | Restart a failed workflow execution |



## getWorkflowExecution

> WorkflowExecution getWorkflowExecution(externalUserId, id, xEnvironment)

Get a workflow execution by id

Get a workflow execution by id, including its inputs, outputs, error and task executions. Covers the executions of the connected user\&#39;s integration instances and of their automations.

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
    // string | The external user id.
    externalUserId: externalUserId_example,
    // number | The id of a workflow execution.
    id: 789,
    // Environment | The environment. (optional)
    xEnvironment: ...,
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
| **externalUserId** | `string` | The external user id. | [Defaults to `undefined`] |
| **id** | `number` | The id of a workflow execution. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |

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
| **200** | The workflow execution object. |  -  |
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | Not found |  -  |
| **500** | Internal server error |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getWorkflowExecutionsPage

> Page getWorkflowExecutionsPage(externalUserId, xEnvironment, status, startDate, endDate, integrationInstanceConfigurationId, pageNumber, source)

Get workflow executions

Get the page of workflow executions of the connected user. Execution input, output and task data are never included in list responses - fetch a single execution by id for the full detail.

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
    // string | The external user id.
    externalUserId: externalUserId_example,
    // Environment | The environment. (optional)
    xEnvironment: ...,
    // WorkflowExecutionStatus | The status of an execution. (optional)
    status: ...,
    // Date | Return only executions that started on the calendar date of this instant, in the server\'s time zone. (optional)
    startDate: 2013-10-20T19:20:30+01:00,
    // Date | Return only executions that ended on the calendar date of this instant, in the server\'s time zone. A running execution has not ended. (optional)
    endDate: 2013-10-20T19:20:30+01:00,
    // number | The id of an integration instance configuration. Matches no automation execution. (optional)
    integrationInstanceConfigurationId: 789,
    // number | The number of the page to return. (optional)
    pageNumber: 56,
    // WorkflowExecutionSource | Which executions to return: the ones of the connected user\'s integration instances (INTEGRATION, the default) or of their automations (AUTOMATION). (optional)
    source: ...,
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
| **externalUserId** | `string` | The external user id. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |
| **status** | `WorkflowExecutionStatus` | The status of an execution. | [Optional] [Defaults to `undefined`] [Enum: CREATED, STARTED, STOPPED, CANCELLED, FAILED, COMPLETED, PAYMENT_REQUIRED, WAITING] |
| **startDate** | `Date` | Return only executions that started on the calendar date of this instant, in the server\&#39;s time zone. | [Optional] [Defaults to `undefined`] |
| **endDate** | `Date` | Return only executions that ended on the calendar date of this instant, in the server\&#39;s time zone. A running execution has not ended. | [Optional] [Defaults to `undefined`] |
| **integrationInstanceConfigurationId** | `number` | The id of an integration instance configuration. Matches no automation execution. | [Optional] [Defaults to `undefined`] |
| **pageNumber** | `number` | The number of the page to return. | [Optional] [Defaults to `0`] |
| **source** | `WorkflowExecutionSource` | Which executions to return: the ones of the connected user\&#39;s integration instances (INTEGRATION, the default) or of their automations (AUTOMATION). | [Optional] [Defaults to `undefined`] [Enum: INTEGRATION, AUTOMATION] |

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
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **500** | Internal server error |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## restartWorkflowExecution

> restartWorkflowExecution(externalUserId, id, xEnvironment)

Restart a failed workflow execution

Restarts a failed workflow execution of the connected user. The same execution continues with the same id, trigger input and completed outputs, and keeps its original workflow version. The failed task runs again and can repeat a write that had already succeeded at the provider. A restart sets a new startDate and clears the error, so the execution can move in a list filtered by date. Only a call authenticated with an API key can restart an execution.

### Example

```ts
import {
  Configuration,
  WorkflowExecutionApi,
} from '';
import type { RestartWorkflowExecutionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new WorkflowExecutionApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // number | The id of a workflow execution.
    id: 789,
    // Environment | The environment. (optional)
    xEnvironment: ...,
  } satisfies RestartWorkflowExecutionRequest;

  try {
    const data = await api.restartWorkflowExecution(body);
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
| **externalUserId** | `string` | The external user id. | [Defaults to `undefined`] |
| **id** | `number` | The id of a workflow execution. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |

### Return type

`void` (Empty response body)

### Authorization

[bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **202** | The restart was accepted. Poll GET /{externalUserId}/workflow-executions/{id} to follow the execution. |  -  |
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **402** | Billing refused the restart. The execution stays FAILED and the same call works after payment. |  -  |
| **403** | Forbidden |  -  |
| **409** | The execution cannot be restarted and reason says why. reason is absent when other writes kept changing the execution; send the request again. |  -  |
| **500** | Internal server error |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)

