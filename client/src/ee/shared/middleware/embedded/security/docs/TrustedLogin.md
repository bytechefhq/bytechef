
# TrustedLogin

An outside login whose access tokens are accepted by the embedded MCP servers of an environment.

## Properties

Name | Type
------------ | -------------
`createdBy` | string
`createdDate` | Date
`environmentId` | number
`externalUserIdClaim` | string
`id` | number
`issuerUri` | string
`lastModifiedBy` | string
`lastModifiedDate` | Date
`name` | string

## Example

```typescript
import type { TrustedLogin } from ''

// TODO: Update the object below with actual values
const example = {
  "createdBy": null,
  "createdDate": null,
  "environmentId": null,
  "externalUserIdClaim": null,
  "id": null,
  "issuerUri": null,
  "lastModifiedBy": null,
  "lastModifiedDate": null,
  "name": null,
} satisfies TrustedLogin

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as TrustedLogin
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


