
# TaskExecution

The execution of a single workflow task, including its input and output.

## Properties

Name | Type
------------ | -------------
`id` | string
`name` | string
`title` | string
`type` | string
`status` | string
`startDate` | Date
`endDate` | Date
`error` | [ExecutionError](ExecutionError.md)
`input` | { [key: string]: any; }
`output` | any

## Example

```typescript
import type { TaskExecution } from ''

// TODO: Update the object below with actual values
const example = {
  "id": null,
  "name": null,
  "title": null,
  "type": null,
  "status": null,
  "startDate": null,
  "endDate": null,
  "error": null,
  "input": null,
  "output": null,
} satisfies TaskExecution

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as TaskExecution
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


