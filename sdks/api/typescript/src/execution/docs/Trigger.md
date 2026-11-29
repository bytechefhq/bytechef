
# Trigger

A component trigger a connected user can subscribe to.

## Properties

Name | Type
------------ | -------------
`description` | string
`hasDynamicOutput` | boolean
`inputSchema` | string
`name` | string
`outputSchema` | string
`title` | string
`type` | string

## Example

```typescript
import type { Trigger } from ''

// TODO: Update the object below with actual values
const example = {
  "description": null,
  "hasDynamicOutput": null,
  "inputSchema": null,
  "name": null,
  "outputSchema": null,
  "title": null,
  "type": null,
} satisfies Trigger

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as Trigger
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


