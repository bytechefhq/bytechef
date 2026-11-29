# TriggerSubscriptionApi

All URIs are relative to */api/embedded/v1*

| Method | HTTP request | Description |
|------------- | ------------- | -------------|
| [**createTriggerSubscription**](TriggerSubscriptionApi.md#createtriggersubscription) | **POST** /{externalUserId}/components/{componentName}/versions/{componentVersion}/triggers/{triggerName}/subscriptions | Subscribes the connected user to a component trigger |
| [**deleteTriggerSubscription**](TriggerSubscriptionApi.md#deletetriggersubscription) | **DELETE** /{externalUserId}/trigger-subscriptions/{id} | Deletes a trigger subscription |
| [**disableTriggerSubscription**](TriggerSubscriptionApi.md#disabletriggersubscription) | **POST** /{externalUserId}/trigger-subscriptions/{id}/disable | Disables a trigger subscription |
| [**enableTriggerSubscription**](TriggerSubscriptionApi.md#enabletriggersubscription) | **POST** /{externalUserId}/trigger-subscriptions/{id}/enable | Enables a trigger subscription |
| [**getComponentTriggers**](TriggerSubscriptionApi.md#getcomponenttriggers) | **GET** /{externalUserId}/components/{componentName}/versions/{componentVersion}/triggers | Returns a list with all the available triggers for a given component |
| [**getTriggerSubscription**](TriggerSubscriptionApi.md#gettriggersubscription) | **GET** /{externalUserId}/trigger-subscriptions/{id} | Returns a trigger subscription |
| [**getTriggerSubscriptions**](TriggerSubscriptionApi.md#gettriggersubscriptions) | **GET** /{externalUserId}/trigger-subscriptions | Returns the connected user\&#39;s trigger subscriptions |
| [**updateTriggerSubscription**](TriggerSubscriptionApi.md#updatetriggersubscription) | **PUT** /{externalUserId}/trigger-subscriptions/{id} | Updates a trigger subscription |



## createTriggerSubscription

> TriggerSubscription createTriggerSubscription(externalUserId, componentName, componentVersion, triggerName, triggerSubscriptionRequest, xEnvironment, xInstanceId)

Subscribes the connected user to a component trigger

Subscribes the connected user to a component trigger and returns the subscription. Trigger events are delivered to the subscription webhook URL, or to the environment webhook URL when none is set. When the trigger cannot be registered, the subscription is removed and the error response carries the error code and no subscription id. When that removal fails too, it carries the id of the subscription that was kept FAILED. While the call runs, the new subscription is listed as FAILED with no error. A connected user can have at most bytechef.embedded.trigger-subscription.max-per-connected-user subscriptions per environment (100 by default, 0 for no limit); beyond it the call answers 400. Only a call authenticated with an API key may set webhookUrl.

### Example

```ts
import {
  Configuration,
  TriggerSubscriptionApi,
} from '';
import type { CreateTriggerSubscriptionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: jwtBearerAuth
    accessToken: "YOUR BEARER TOKEN",
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new TriggerSubscriptionApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // string | The component name.
    componentName: componentName_example,
    // number | The component version.
    componentVersion: 56,
    // string | The name of the trigger to subscribe to.
    triggerName: triggerName_example,
    // TriggerSubscriptionRequest
    triggerSubscriptionRequest: ...,
    // Environment | The environment. (optional)
    xEnvironment: ...,
    // number | The integration instance Id that uniquely identifies the connected user\'s specific integration instance. It must belong to the connected user, otherwise the call is rejected with 403, and to an integration of the requested component in the requested environment, otherwise the call is rejected with 400 USER_INPUT_ERROR. When omitted, the first instance of the integration is used. (optional)
    xInstanceId: 1234,
  } satisfies CreateTriggerSubscriptionRequest;

  try {
    const data = await api.createTriggerSubscription(body);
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
| **componentName** | `string` | The component name. | [Defaults to `undefined`] |
| **componentVersion** | `number` | The component version. | [Defaults to `undefined`] |
| **triggerName** | `string` | The name of the trigger to subscribe to. | [Defaults to `undefined`] |
| **triggerSubscriptionRequest** | [TriggerSubscriptionRequest](TriggerSubscriptionRequest.md) |  | |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |
| **xInstanceId** | `number` | The integration instance Id that uniquely identifies the connected user\&#39;s specific integration instance. It must belong to the connected user, otherwise the call is rejected with 403, and to an integration of the requested component in the requested environment, otherwise the call is rejected with 400 USER_INPUT_ERROR. When omitted, the first instance of the integration is used. | [Optional] [Defaults to `undefined`] |

### Return type

[**TriggerSubscription**](TriggerSubscription.md)

### Authorization

[jwtBearerAuth](../README.md#jwtBearerAuth), [bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: `application/json`
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The trigger subscription object. |  -  |
| **400** | The request is invalid. errors[].code is USER_INPUT_ERROR, or NO_TRIGGER on create when the component, its version or the trigger does not exist. triggerSubscriptionId is set only when enabling or updating an existing subscription found a required connection missing; validation errors carry no id and change nothing. |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | Not found |  -  |
| **499** | The app failed while ByteChef registered or unregistered the trigger. errors[].code is API_ERROR, TIMEOUT_ERROR or OAUTH_REFRESH and errors[].meta.origin is remote-provider. triggerSubscriptionId is set on enable and update, and on create only when the failed subscription could not be removed. |  -  |
| **500** | ByteChef failed locally. errors[].code is INTERNAL_ERROR, errors[].meta.origin is bytechef and the detail is a generic message; the cause is in the server log. triggerSubscriptionId is set when registering, unregistering or redeploying the trigger of an existing subscription failed, and on create only when the failed subscription could not be removed. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## deleteTriggerSubscription

> deleteTriggerSubscription(externalUserId, id, xEnvironment)

Deletes a trigger subscription

Unregisters the trigger and deletes the subscription.

### Example

```ts
import {
  Configuration,
  TriggerSubscriptionApi,
} from '';
import type { DeleteTriggerSubscriptionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: jwtBearerAuth
    accessToken: "YOUR BEARER TOKEN",
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new TriggerSubscriptionApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // number | The id of the trigger subscription.
    id: 789,
    // Environment | The environment. (optional)
    xEnvironment: ...,
  } satisfies DeleteTriggerSubscriptionRequest;

  try {
    const data = await api.deleteTriggerSubscription(body);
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
| **id** | `number` | The id of the trigger subscription. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |

### Return type

`void` (Empty response body)

### Authorization

[jwtBearerAuth](../README.md#jwtBearerAuth), [bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **204** | The subscription was deleted successfully. |  -  |
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | The trigger subscription does not exist, or does not belong to this connected user and environment. errors[].code is NOT_FOUND. |  -  |
| **500** | Internal server error |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## disableTriggerSubscription

> disableTriggerSubscription(externalUserId, id, xEnvironment)

Disables a trigger subscription

Unregisters the trigger and disables the subscription. Running executions of the subscription are stopped.

### Example

```ts
import {
  Configuration,
  TriggerSubscriptionApi,
} from '';
import type { DisableTriggerSubscriptionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: jwtBearerAuth
    accessToken: "YOUR BEARER TOKEN",
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new TriggerSubscriptionApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // number | The id of the trigger subscription.
    id: 789,
    // Environment | The environment. (optional)
    xEnvironment: ...,
  } satisfies DisableTriggerSubscriptionRequest;

  try {
    const data = await api.disableTriggerSubscription(body);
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
| **id** | `number` | The id of the trigger subscription. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |

### Return type

`void` (Empty response body)

### Authorization

[jwtBearerAuth](../README.md#jwtBearerAuth), [bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **204** | The subscription was disabled successfully. |  -  |
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | The trigger subscription does not exist, or does not belong to this connected user and environment. errors[].code is NOT_FOUND. |  -  |
| **500** | Internal server error |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## enableTriggerSubscription

> enableTriggerSubscription(externalUserId, id, xEnvironment)

Enables a trigger subscription

Registers the trigger and enables the subscription. When the trigger cannot be registered, the subscription is left FAILED and the error response carries the error code and the subscription id. A subscription whose integration instance was disabled or deleted, or whose connected user is disabled, cannot be enabled.

### Example

```ts
import {
  Configuration,
  TriggerSubscriptionApi,
} from '';
import type { EnableTriggerSubscriptionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: jwtBearerAuth
    accessToken: "YOUR BEARER TOKEN",
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new TriggerSubscriptionApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // number | The id of the trigger subscription.
    id: 789,
    // Environment | The environment. (optional)
    xEnvironment: ...,
  } satisfies EnableTriggerSubscriptionRequest;

  try {
    const data = await api.enableTriggerSubscription(body);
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
| **id** | `number` | The id of the trigger subscription. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |

### Return type

`void` (Empty response body)

### Authorization

[jwtBearerAuth](../README.md#jwtBearerAuth), [bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **204** | The subscription was enabled successfully. |  -  |
| **400** | The request is invalid. errors[].code is USER_INPUT_ERROR, or NO_TRIGGER on create when the component, its version or the trigger does not exist. triggerSubscriptionId is set only when enabling or updating an existing subscription found a required connection missing; validation errors carry no id and change nothing. |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | The trigger subscription does not exist, or does not belong to this connected user and environment. errors[].code is NOT_FOUND. |  -  |
| **499** | The app failed while ByteChef registered or unregistered the trigger. errors[].code is API_ERROR, TIMEOUT_ERROR or OAUTH_REFRESH and errors[].meta.origin is remote-provider. triggerSubscriptionId is set on enable and update, and on create only when the failed subscription could not be removed. |  -  |
| **500** | ByteChef failed locally. errors[].code is INTERNAL_ERROR, errors[].meta.origin is bytechef and the detail is a generic message; the cause is in the server log. triggerSubscriptionId is set when registering, unregistering or redeploying the trigger of an existing subscription failed, and on create only when the failed subscription could not be removed. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getComponentTriggers

> Array&lt;Trigger&gt; getComponentTriggers(externalUserId, componentName, componentVersion, xEnvironment)

Returns a list with all the available triggers for a given component

Returns a list with all the available triggers for a given component. The call must be made for the connected user in the path; a connected user\&#39;s token for another user is rejected with 401.

### Example

```ts
import {
  Configuration,
  TriggerSubscriptionApi,
} from '';
import type { GetComponentTriggersRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: jwtBearerAuth
    accessToken: "YOUR BEARER TOKEN",
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new TriggerSubscriptionApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // string | The component name.
    componentName: componentName_example,
    // number | The component version.
    componentVersion: 56,
    // Environment | The environment. (optional)
    xEnvironment: ...,
  } satisfies GetComponentTriggersRequest;

  try {
    const data = await api.getComponentTriggers(body);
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
| **componentName** | `string` | The component name. | [Defaults to `undefined`] |
| **componentVersion** | `number` | The component version. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |

### Return type

[**Array&lt;Trigger&gt;**](Trigger.md)

### Authorization

[jwtBearerAuth](../README.md#jwtBearerAuth), [bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The list of component trigger objects. |  -  |
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | Not found |  -  |
| **500** | Internal server error |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getTriggerSubscription

> TriggerSubscription getTriggerSubscription(externalUserId, id, xEnvironment)

Returns a trigger subscription

Returns a single trigger subscription object.

### Example

```ts
import {
  Configuration,
  TriggerSubscriptionApi,
} from '';
import type { GetTriggerSubscriptionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: jwtBearerAuth
    accessToken: "YOUR BEARER TOKEN",
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new TriggerSubscriptionApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // number | The id of the trigger subscription.
    id: 789,
    // Environment | The environment. (optional)
    xEnvironment: ...,
  } satisfies GetTriggerSubscriptionRequest;

  try {
    const data = await api.getTriggerSubscription(body);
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
| **id** | `number` | The id of the trigger subscription. | [Defaults to `undefined`] |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |

### Return type

[**TriggerSubscription**](TriggerSubscription.md)

### Authorization

[jwtBearerAuth](../README.md#jwtBearerAuth), [bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The trigger subscription object. |  -  |
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | The trigger subscription does not exist, or does not belong to this connected user and environment. errors[].code is NOT_FOUND. |  -  |
| **500** | Internal server error |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getTriggerSubscriptions

> Array&lt;TriggerSubscription&gt; getTriggerSubscriptions(externalUserId, xEnvironment)

Returns the connected user\&#39;s trigger subscriptions

Returns the connected user\&#39;s trigger subscriptions.

### Example

```ts
import {
  Configuration,
  TriggerSubscriptionApi,
} from '';
import type { GetTriggerSubscriptionsRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: jwtBearerAuth
    accessToken: "YOUR BEARER TOKEN",
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new TriggerSubscriptionApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // Environment | The environment. (optional)
    xEnvironment: ...,
  } satisfies GetTriggerSubscriptionsRequest;

  try {
    const data = await api.getTriggerSubscriptions(body);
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

### Return type

[**Array&lt;TriggerSubscription&gt;**](TriggerSubscription.md)

### Authorization

[jwtBearerAuth](../README.md#jwtBearerAuth), [bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The list of trigger subscription objects. |  -  |
| **400** | Bad request |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | Not found |  -  |
| **500** | Internal server error |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## updateTriggerSubscription

> TriggerSubscription updateTriggerSubscription(externalUserId, id, triggerSubscriptionRequest, xEnvironment)

Updates a trigger subscription

Replaces the input, name, external id and webhook URL of a trigger subscription; a field left out is cleared. When the subscription is ENABLED, the trigger is unregistered, which stops running executions of the subscription, and registered again with the new input. When the new configuration cannot be saved, the previous trigger is registered again and the subscription stays ENABLED with its previous configuration. When the old trigger cannot be unregistered, the previous trigger cannot be restored or the new trigger cannot be registered, the subscription is left FAILED. In these cases the error response carries the error code and the subscription id. A subscription in any other status keeps its status and is not registered; enable it to register the trigger. A subscription whose integration instance is disabled or was deleted cannot be updated. Only a call authenticated with an API key may change webhookUrl.

### Example

```ts
import {
  Configuration,
  TriggerSubscriptionApi,
} from '';
import type { UpdateTriggerSubscriptionRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const config = new Configuration({ 
    // Configure HTTP bearer authorization: jwtBearerAuth
    accessToken: "YOUR BEARER TOKEN",
    // Configure HTTP bearer authorization: bearerAuth
    accessToken: "YOUR BEARER TOKEN",
  });
  const api = new TriggerSubscriptionApi(config);

  const body = {
    // string | The external user id.
    externalUserId: externalUserId_example,
    // number | The id of the trigger subscription.
    id: 789,
    // TriggerSubscriptionRequest
    triggerSubscriptionRequest: ...,
    // Environment | The environment. (optional)
    xEnvironment: ...,
  } satisfies UpdateTriggerSubscriptionRequest;

  try {
    const data = await api.updateTriggerSubscription(body);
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
| **id** | `number` | The id of the trigger subscription. | [Defaults to `undefined`] |
| **triggerSubscriptionRequest** | [TriggerSubscriptionRequest](TriggerSubscriptionRequest.md) |  | |
| **xEnvironment** | `Environment` | The environment. | [Optional] [Defaults to `undefined`] [Enum: DEVELOPMENT, STAGING, PRODUCTION] |

### Return type

[**TriggerSubscription**](TriggerSubscription.md)

### Authorization

[jwtBearerAuth](../README.md#jwtBearerAuth), [bearerAuth](../README.md#bearerAuth)

### HTTP request headers

- **Content-Type**: `application/json`
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The trigger subscription object. |  -  |
| **400** | The request is invalid. errors[].code is USER_INPUT_ERROR, or NO_TRIGGER on create when the component, its version or the trigger does not exist. triggerSubscriptionId is set only when enabling or updating an existing subscription found a required connection missing; validation errors carry no id and change nothing. |  -  |
| **401** | Unauthorized |  -  |
| **403** | Forbidden |  -  |
| **404** | The trigger subscription does not exist, or does not belong to this connected user and environment. errors[].code is NOT_FOUND. |  -  |
| **499** | The app failed while ByteChef registered or unregistered the trigger. errors[].code is API_ERROR, TIMEOUT_ERROR or OAUTH_REFRESH and errors[].meta.origin is remote-provider. triggerSubscriptionId is set on enable and update, and on create only when the failed subscription could not be removed. |  -  |
| **500** | ByteChef failed locally. errors[].code is INTERNAL_ERROR, errors[].meta.origin is bytechef and the detail is a generic message; the cause is in the server log. triggerSubscriptionId is set when registering, unregistering or redeploying the trigger of an existing subscription failed, and on create only when the failed subscription could not be removed. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)

