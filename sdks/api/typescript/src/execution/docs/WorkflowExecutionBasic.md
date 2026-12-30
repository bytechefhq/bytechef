
# WorkflowExecutionBasic

A workflow execution list row. Never carries execution data - fetch the execution by id for inputs, outputs and task executions.

## Properties

Name | Type
------------ | -------------
`id` | number
`source` | [WorkflowExecutionSource](WorkflowExecutionSource.md)
`status` | [WorkflowExecutionStatus](WorkflowExecutionStatus.md)
`startDate` | Date
`endDate` | Date
`error` | [ExecutionError](ExecutionError.md)
`integration` | [IntegrationReference](IntegrationReference.md)
`workflow` | [WorkflowReference](WorkflowReference.md)

## Example

```typescript
import type { WorkflowExecutionBasic } from ''

// TODO: Update the object below with actual values
const example = {
  "id": null,
  "source": null,
  "status": null,
  "startDate": null,
  "endDate": null,
  "error": null,
  "integration": null,
  "workflow": null,
} satisfies WorkflowExecutionBasic

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as WorkflowExecutionBasic
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


