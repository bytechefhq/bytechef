
# FireAppEvent500Response


## Properties

Name | Type
------------ | -------------
`title` | string
`status` | number
`detail` | string
`instance` | string
`failedWorkflows` | Array&lt;string&gt;

## Example

```typescript
import type { FireAppEvent500Response } from ''

// TODO: Update the object below with actual values
const example = {
  "title": null,
  "status": null,
  "detail": null,
  "instance": null,
  "failedWorkflows": null,
} satisfies FireAppEvent500Response

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as FireAppEvent500Response
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


