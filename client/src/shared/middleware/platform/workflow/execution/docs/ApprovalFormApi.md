# ApprovalFormApi

All URIs are relative to */api/platform/internal*

| Method | HTTP request | Description |
|------------- | ------------- | -------------|
| [**getApprovalForm**](ApprovalFormApi.md#getapprovalform) | **GET** /approval-form/{id} | Get an approval form |
| [**submitApprovalFormResponse**](ApprovalFormApi.md#submitapprovalformresponse) | **POST** /approval-form/{id}/responses | Answer a request as the signed-in person |



## getApprovalForm

> ApprovalForm getApprovalForm(id)

Get an approval form

Get an approval form.

### Example

```ts
import {
  Configuration,
  ApprovalFormApi,
} from '';
import type { GetApprovalFormRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new ApprovalFormApi();

  const body = {
    // string | The id of an approval form.
    id: id_example,
  } satisfies GetApprovalFormRequest;

  try {
    const data = await api.getApprovalForm(body);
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
| **id** | `string` | The id of an approval form. | [Defaults to `undefined`] |

### Return type

[**ApprovalForm**](ApprovalForm.md)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: Not defined
- **Accept**: `application/json`


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **200** | Successful operation. |  -  |
| **401** | The request can only be read by the people on its list, and nobody is signed in. |  -  |
| **403** | The signed-in person is not on the list of the request. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


## submitApprovalFormResponse

> submitApprovalFormResponse(id, requestBody)

Answer a request as the signed-in person

Answer a request that has a list of people who can answer, as the signed-in person.

### Example

```ts
import {
  Configuration,
  ApprovalFormApi,
} from '';
import type { SubmitApprovalFormResponseRequest } from '';

async function example() {
  console.log("🚀 Testing  SDK...");
  const api = new ApprovalFormApi();

  const body = {
    // string | The id of an approval form.
    id: id_example,
    // { [key: string]: any; }
    requestBody: Object,
  } satisfies SubmitApprovalFormResponseRequest;

  try {
    const data = await api.submitApprovalFormResponse(body);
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
| **id** | `string` | The id of an approval form. | [Defaults to `undefined`] |
| **requestBody** | `{ [key: string]: any; }` |  | |

### Return type

`void` (Empty response body)

### Authorization

No authorization required

### HTTP request headers

- **Content-Type**: `application/json`
- **Accept**: Not defined


### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **204** | Successful operation. |  -  |
| **400** | The id is invalid, the request has no list, or the response is not valid. |  -  |
| **401** | Nobody is signed in. |  -  |
| **403** | The signed-in person cannot answer the request, which stays open. |  -  |
| **409** | The request is not waiting for a response yet. |  -  |
| **410** | The request was already answered or has expired. |  -  |
| **422** | The workflow failed. |  -  |

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)

