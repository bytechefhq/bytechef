
# WorkflowExecutionRestartProblem

The problem detail of a refused workflow execution restart.

## Properties

Name | Type
------------ | -------------
`title` | string
`status` | number
`detail` | string
`reason` | string

## Example

```typescript
import type { WorkflowExecutionRestartProblem } from ''

// TODO: Update the object below with actual values
const example = {
  "title": null,
  "status": null,
  "detail": null,
  "reason": null,
} satisfies WorkflowExecutionRestartProblem

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as WorkflowExecutionRestartProblem
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


