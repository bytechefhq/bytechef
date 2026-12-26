
# Project

A group of workflows that make one logical project.

## Properties

Name | Type
------------ | -------------
`createdBy` | string
`createdDate` | Date
`description` | string
`id` | number
`lastModifiedBy` | string
`lastModifiedDate` | Date
`name` | string
`lastPublishedDate` | Date
`lastStatus` | [ProjectStatus](ProjectStatus.md)
`lastProjectVersion` | number
`uuid` | string
`visibility` | string
`category` | [Category](Category.md)
`codeWorkflow` | boolean
`codeWorkflowLanguage` | string
`developmentDeploymentCount` | number
`projectWorkflowIds` | Array&lt;number&gt;
`publishable` | boolean
`tags` | [Array&lt;Tag&gt;](Tag.md)
`unpublishedChanges` | boolean
`workspaceId` | number
`version` | number

## Example

```typescript
import type { Project } from ''

// TODO: Update the object below with actual values
const example = {
  "createdBy": null,
  "createdDate": null,
  "description": null,
  "id": null,
  "lastModifiedBy": null,
  "lastModifiedDate": null,
  "name": null,
  "lastPublishedDate": null,
  "lastStatus": null,
  "lastProjectVersion": null,
  "uuid": null,
  "visibility": null,
  "category": null,
  "codeWorkflow": null,
  "codeWorkflowLanguage": null,
  "developmentDeploymentCount": null,
  "projectWorkflowIds": null,
  "publishable": null,
  "tags": null,
  "unpublishedChanges": null,
  "workspaceId": null,
  "version": null,
} satisfies Project

console.log(example)

// Convert the instance to a JSON string
const exampleJSON: string = JSON.stringify(example)
console.log(exampleJSON)

// Parse the JSON string back to an object
const exampleParsed = JSON.parse(exampleJSON) as Project
console.log(exampleParsed)
```

[[Back to top]](#) [[Back to API list]](../README.md#api-endpoints) [[Back to Model list]](../README.md#models) [[Back to README]](../README.md)


