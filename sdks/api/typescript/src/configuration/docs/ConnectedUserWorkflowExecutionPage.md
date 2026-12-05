
# ConnectedUserWorkflowExecutionPage

A page of runs of a workflow.

## Properties

Name | Type
------------ | -------------
`content` | [Array&lt;ConnectedUserWorkflowExecution&gt;](ConnectedUserWorkflowExecution.md)
`totalPages` | number

## Example

```typescript
import type { ConnectedUserWorkflowExecutionPage } from ''

// TODO: Update the object below with actual values
const example = {
  "content": null,
  "totalPages": null,
} satisfies ConnectedUserWorkflowExecutionPage

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as ConnectedUserWorkflowExecutionPage
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


