# TrustedLoginApi

All URIs are relative to */api/embedded/internal*

| Method | HTTP request | Description |
|------------- | ------------- | -------------|
| [**createTrustedLogin**](TrustedLoginApi.md#createtrustedlogin) | **POST** /trusted-logins | Create a new trusted login |
| [**deleteTrustedLogin**](TrustedLoginApi.md#deletetrustedlogin) | **DELETE** /trusted-logins/{id} | Delete a trusted login |
| [**getTrustedLogin**](TrustedLoginApi.md#gettrustedlogin) | **GET** /trusted-logins/{id} | Get a trusted login by id |
| [**getTrustedLogins**](TrustedLoginApi.md#gettrustedlogins) | **GET** /trusted-logins | Get trusted logins |
| [**updateTrustedLogin**](TrustedLoginApi.md#updatetrustedlogin) | **PUT** /trusted-logins/{id} | Update an existing trusted login |



## createTrustedLogin

> TrustedLogin createTrustedLogin(trustedLogin)

Create a new trusted login

Create a new trusted login.

### Example

```ts
import {
  Configuration,
  TrustedLoginApi,
} from '';
import type { CreateTrustedLoginRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new TrustedLoginApi();

  const body = {
    // TrustedLogin
    trustedLogin: ...,
  } satisfies CreateTrustedLoginRequest;

  try {
    const data = await api.createTrustedLogin(body);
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
| **trustedLogin** | [TrustedLogin](TrustedLogin.md) |  | |

### Return type

[**TrustedLogin**](TrustedLogin.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: `application/json`
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The trusted login object. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## deleteTrustedLogin

> deleteTrustedLogin(id)

Delete a trusted login

Delete a trusted login.

### Example

```ts
import {
  Configuration,
  TrustedLoginApi,
} from '';
import type { DeleteTrustedLoginRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new TrustedLoginApi();

  const body = {
    // number | The id of a trusted login.
    id: 789,
  } satisfies DeleteTrustedLoginRequest;

  try {
    const data = await api.deleteTrustedLogin(body);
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
| **id** | `number` | The id of a trusted login. | [Defaults to `undefined`] |

### Return type

`void` (Empty response body)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: Not defined


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **204** | Successful operation. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getTrustedLogin

> TrustedLogin getTrustedLogin(id)

Get a trusted login by id

Get a trusted login by id.

### Example

```ts
import {
  Configuration,
  TrustedLoginApi,
} from '';
import type { GetTrustedLoginRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new TrustedLoginApi();

  const body = {
    // number | The id of a trusted login.
    id: 789,
  } satisfies GetTrustedLoginRequest;

  try {
    const data = await api.getTrustedLogin(body);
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
| **id** | `number` | The id of a trusted login. | [Defaults to `undefined`] |

### Return type

[**TrustedLogin**](TrustedLogin.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The trusted login object. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## getTrustedLogins

> Array&lt;TrustedLogin&gt; getTrustedLogins(environmentId)

Get trusted logins

Get trusted logins.

### Example

```ts
import {
  Configuration,
  TrustedLoginApi,
} from '';
import type { GetTrustedLoginsRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new TrustedLoginApi();

  const body = {
    // number | The id of an environment.
    environmentId: 789,
  } satisfies GetTrustedLoginsRequest;

  try {
    const data = await api.getTrustedLogins(body);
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
| **environmentId** | `number` | The id of an environment. | [Defaults to `undefined`] |

### Return type

[**Array&lt;TrustedLogin&gt;**](TrustedLogin.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The list of trusted logins. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## updateTrustedLogin

> TrustedLogin updateTrustedLogin(id, trustedLogin)

Update an existing trusted login

Update an existing trusted login.

### Example

```ts
import {
  Configuration,
  TrustedLoginApi,
} from '';
import type { UpdateTrustedLoginRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new TrustedLoginApi();

  const body = {
    // number | The id of a trusted login.
    id: 789,
    // TrustedLogin
    trustedLogin: ...,
  } satisfies UpdateTrustedLoginRequest;

  try {
    const data = await api.updateTrustedLogin(body);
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
| **id** | `number` | The id of a trusted login. | [Defaults to `undefined`] |
| **trustedLogin** | [TrustedLogin](TrustedLogin.md) |  | |

### Return type

[**TrustedLogin**](TrustedLogin.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: `application/json`
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | The trusted login object. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)

