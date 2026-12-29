# WorkflowExecutionApi

All URIs are relative to */api/embedded/v1*

| Method | HTTP request | Description |
|------------- | ------------- | -------------|
| [**getWorkflowExecution**](WorkflowExecutionApi.md#getworkflowexecution) | **GET** /{externalUserId}/workflow-executions/{id} | Get a workflow execution by id |
| [**getWorkflowExecutionsPage**](WorkflowExecutionApi.md#getworkflowexecutionspage) | **GET** /{externalUserId}/workflow-executions | Get workflow executions |



## getWorkflowExecution

> WorkflowExecution getWorkflowExecution(externalUserId, id)

Get a workflow execution by id

Get a workflow execution by id, including its inputs, outputs, error and task executions. Only executions of the connected user\&#39;s own integration instances are returned.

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

> Page getWorkflowExecutionsPage(externalUserId, xEnvironment, status, startDate, endDate, integrationInstanceConfigurationId, pageNumber)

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
    // number | The id of an integration instance configuration. (optional)
    integrationInstanceConfigurationId: 789,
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
| **externalUserId** | `string` | The external user id. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |
| **status** | `WorkflowExecutionStatus` | The status of an execution. | [Optional] [Defaults to `undefined`] [Enum: CREATED, STARTED, STOPPED, CANCELLED, FAILED, COMPLETED, PAYMENT_REQUIRED, WAITING] |
| **startDate** | `Date` | Return only executions that started on the calendar date of this instant, in the server\&#39;s time zone. | [Optional] [Defaults to `undefined`] |
| **endDate** | `Date` | Return only executions that ended on the calendar date of this instant, in the server\&#39;s time zone. A running execution has not ended. | [Optional] [Defaults to `undefined`] |
| **integrationInstanceConfigurationId** | `number` | The id of an integration instance configuration. | [Optional] [Defaults to `undefined`] |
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
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **500** | Internal server error |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)

