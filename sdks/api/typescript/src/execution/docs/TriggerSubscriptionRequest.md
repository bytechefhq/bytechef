
# TriggerSubscriptionRequest

The parameters of a trigger subscription.

## Properties

Name | Type
------------ | -------------
`externalId` | string
`input` | { [key: string]: any; }
`name` | string
`webhookUrl` | string

## Example

```typescript
import type { TriggerSubscriptionRequest } from ''

// TODO: Update the object below with actual values
const example = {
  "externalId": null,
  "input": null,
  "name": null,
  "webhookUrl": null,
} satisfies TriggerSubscriptionRequest

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as TriggerSubscriptionRequest
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


