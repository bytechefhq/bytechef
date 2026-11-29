
# TriggerSubscriptionFailure

An error of a trigger subscription operation. errors[].code is a trigger subscription error code (USER_INPUT_ERROR, API_ERROR, TIMEOUT_ERROR, OAUTH_REFRESH, NO_TRIGGER, INTERNAL_ERROR) or NOT_FOUND.

## Properties

Name | Type
------------ | -------------
`errors` | [Array&lt;ErrorsInner&gt;](ErrorsInner.md)
`triggerSubscriptionId` | number

## Example

```typescript
import type { TriggerSubscriptionFailure } from ''

// TODO: Update the object below with actual values
const example = {
  "errors": null,
  "triggerSubscriptionId": null,
} satisfies TriggerSubscriptionFailure

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as TriggerSubscriptionFailure
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


