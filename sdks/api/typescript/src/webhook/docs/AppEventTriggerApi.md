# AppEventTriggerApi

All URIs are relative to */api/embedded/v1*

| Method | HTTP request | Description |
|------------- | ------------- | -------------|
| [**fireAppEvent**](AppEventTriggerApi.md#fireappevent) | **POST** /{externalUserId}/app-events/{eventName} | Fire an App Event |
| [**fireFrontendAppEvent**](AppEventTriggerApi.md#firefrontendappevent) | **POST** /app-events/{eventName} | Fire an App Event |



## fireAppEvent

> fireAppEvent(externalUserId, eventName, idempotencyKey, xEnvironment, body)

Fire an App Event

Fires an App Event for the connected user identified by external user id, starting every one of their enabled workflows that has an App Event trigger with this event selected. The request body is the payload of the event, any JSON value; an empty body counts as an empty object. Returns no body when every one of these workflows has a recorded run, and also when there is none; inspect the runs through the workflow executions endpoints. If one or more workflows could not be started, the others still run and the response is a 500 problem detail whose failedWorkflows property lists the workflows that were not started. After a 500, or when no response arrives, repeat the request with the same Idempotency-Key and the same payload: a workflow that this key already started is not started again. If the 500 does not go away, look at the workflows in failedWorkflows. A key is kept for at least 24 hours after its last use by default; after that, the same key starts the workflows again.

### Example

```ts
import {
  Configuration,
  AppEventTriggerApi,
} from '';
import type { FireAppEventRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new AppEventTriggerApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // string | The name of the App Event, case-sensitive.
    eventName: eventName_example,
    // string | Identifies this occurrence of the event, for example by an order id. Send the same key when you repeat a request and a new key for a new occurrence. A key belongs to one connected user, one environment and one event. Using it again with a different payload gives a 409.
    idempotencyKey: idempotencyKey_example,
    // Environment | The environment in which the event fires. Without it, the event fires in PRODUCTION. (optional)
    xEnvironment: ...,
    // any | The payload of the event. (optional)
    body: ...,
  } satisfies FireAppEventRequest;

  try {
    const data = await api.fireAppEvent(body);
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
| **eventName** | `string` | The name of the App Event, case-sensitive. | [Defaults to `undefined`] |
| **idempotencyKey** | `string` | Identifies this occurrence of the event, for example by an order id. Send the same key when you repeat a request and a new key for a new occurrence. A key belongs to one connected user, one environment and one event. Using it again with a different payload gives a 409. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment in which the event fires. Without it, the event fires in PRODUCTION. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |
| **body** | `any` | The payload of the event. | [Optional] |

### Return type

`void` (Empty response body)

### Authorization

[bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: `application/json`
- **Accept**: `application/json`, `application/problem+json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **204** | Successful operation. |  -  |
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | Not found |  -  |
| **409** | Conflict |  -  |
| **415** | Unsupported media type |  -  |
| **500** | Some workflows could not be started, or the event could not be processed. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## fireFrontendAppEvent

> fireFrontendAppEvent(eventName, idempotencyKey, xEnvironment, body)

Fire an App Event

Fires an App Event for the connected user, starting every one of their enabled workflows that has an App Event trigger with this event selected. The request body is the payload of the event, any JSON value; an empty body counts as an empty object. Returns no body when every one of these workflows has a recorded run, and also when there is none; inspect the runs through the workflow executions endpoints. If one or more workflows could not be started, the others still run and the response is a 500 problem detail whose failedWorkflows property lists the workflows that were not started. After a 500, or when no response arrives, repeat the request with the same Idempotency-Key and the same payload: a workflow that this key already started is not started again. If the 500 does not go away, look at the workflows in failedWorkflows. A key is kept for at least 24 hours after its last use by default; after that, the same key starts the workflows again.

### Example

```ts
import {
  Configuration,
  AppEventTriggerApi,
} from '';
import type { FireFrontendAppEventRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: jwtBearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new AppEventTriggerApi(config);

  const body = {
    // string | The name of the App Event, case-sensitive.
    eventName: eventName_example,
    // string | Identifies this occurrence of the event, for example by an order id. Send the same key when you repeat a request and a new key for a new occurrence. A key belongs to one connected user, one environment and one event. Using it again with a different payload gives a 409.
    idempotencyKey: idempotencyKey_example,
    // Environment | The environment in which the event fires. Without it, the event fires in PRODUCTION. (optional)
    xEnvironment: ...,
    // any | The payload of the event. (optional)
    body: ...,
  } satisfies FireFrontendAppEventRequest;

  try {
    const data = await api.fireFrontendAppEvent(body);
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
| **eventName** | `string` | The name of the App Event, case-sensitive. | [Defaults to `undefined`] |
| **idempotencyKey** | `string` | Identifies this occurrence of the event, for example by an order id. Send the same key when you repeat a request and a new key for a new occurrence. A key belongs to one connected user, one environment and one event. Using it again with a different payload gives a 409. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment in which the event fires. Without it, the event fires in PRODUCTION. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |
| **body** | `any` | The payload of the event. | [Optional] |

### Return type

`void` (Empty response body)

### Authorization

[jwtBearerAuth](../README.md#jwtBearerAuth)

### HTTP request headers

- **Content-Type**: `application/json`
- **Accept**: `application/json`, `application/problem+json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **204** | Successful operation. |  -  |
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | Not found |  -  |
| **409** | Conflict |  -  |
| **415** | Unsupported media type |  -  |
| **500** | Some workflows could not be started, or the event could not be processed. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)

