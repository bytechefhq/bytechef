
# PublishProjectRequest


## Properties

Name | Type
------------ | -------------
`acknowledgedContentKeys` | Array&lt;string&gt;
`acknowledgedUnreadKeys` | Array&lt;string&gt;
`description` | string

## Example

```typescript
import type { PublishProjectRequest } from ''

// TODO: Update the object below with actual values
const example = {
  "acknowledgedContentKeys": null,
  "acknowledgedUnreadKeys": null,
  "description": null,
} satisfies PublishProjectRequest

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as PublishProjectRequest
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


