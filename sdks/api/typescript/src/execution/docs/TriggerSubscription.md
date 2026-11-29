
# TriggerSubscription

A subscription of a connected user to a component trigger.

## Properties

Name | Type
------------ | -------------
`componentName` | string
`componentVersion` | number
`createdDate` | Date
`error` | [TriggerSubscriptionError](TriggerSubscriptionError.md)
`externalId` | string
`id` | number
`input` | { [key: string]: any; }
`lastDeliveryError` | string
`lastDeliveryStatus` | string
`lastEventDate` | Date
`lastModifiedDate` | Date
`name` | string
`staticWebhookUrl` | string
`status` | [TriggerSubscriptionStatus](TriggerSubscriptionStatus.md)
`triggerName` | string
`webhookUrl` | string

## Example

```typescript
import type { TriggerSubscription } from ''

// TODO: Update the object below with actual values
const example = {
  "componentName": null,
  "componentVersion": null,
  "createdDate": null,
  "error": null,
  "externalId": null,
  "id": null,
  "input": null,
  "lastDeliveryError": null,
  "lastDeliveryStatus": null,
  "lastEventDate": null,
  "lastModifiedDate": null,
  "name": null,
  "staticWebhookUrl": null,
  "status": null,
  "triggerName": null,
  "webhookUrl": null,
} satisfies TriggerSubscription

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as TriggerSubscription
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


