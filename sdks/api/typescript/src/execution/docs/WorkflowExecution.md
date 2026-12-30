
# WorkflowExecution

The full detail of a workflow execution, including inputs, outputs, error and task executions.

## Properties

Name | Type
------------ | -------------
`id` | number
`source` | [WorkflowExecutionSource](WorkflowExecutionSource.md)
`status` | [WorkflowExecutionStatus](WorkflowExecutionStatus.md)
`startDate` | Date
`endDate` | Date
`error` | [ExecutionError](ExecutionError.md)
`inputs` | { [key: string]: any; }
`outputs` | { [key: string]: any; }
`integration` | [IntegrationReference](IntegrationReference.md)
`workflow` | [WorkflowReference](WorkflowReference.md)
`taskExecutions` | [Array&lt;TaskExecution&gt;](TaskExecution.md)

## Example

```typescript
import type { WorkflowExecution } from ''

// TODO: Update the object below with actual values
const example = {
  "id": null,
  "source": null,
  "status": null,
  "startDate": null,
  "endDate": null,
  "error": null,
  "inputs": null,
  "outputs": null,
  "integration": null,
  "workflow": null,
  "taskExecutions": null,
} satisfies WorkflowExecution

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as WorkflowExecution
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


