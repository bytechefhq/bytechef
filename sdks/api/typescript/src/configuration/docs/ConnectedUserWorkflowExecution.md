
# ConnectedUserWorkflowExecution

A run of a workflow.

## Properties

Name | Type
------------ | -------------
`id` | number
`status` | string
`startDate` | Date
`endDate` | Date
`error` | string

## Example

```typescript
import type { ConnectedUserWorkflowExecution } from ''

// TODO: Update the object below with actual values
const example = {
  "id": null,
  "status": null,
  "startDate": null,
  "endDate": null,
  "error": null,
} satisfies ConnectedUserWorkflowExecution

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as ConnectedUserWorkflowExecution
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


