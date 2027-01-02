
# ProjectPullResult

What a pull from the git repository did with the project.

## Properties

Name | Type
------------ | -------------
`publishBlockers` | Array&lt;string&gt;
`published` | boolean

## Example

```typescript
import type { ProjectPullResult } from ''

// TODO: Update the object below with actual values
const example = {
  "publishBlockers": null,
  "published": null,
} satisfies ProjectPullResult

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as ProjectPullResult
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


