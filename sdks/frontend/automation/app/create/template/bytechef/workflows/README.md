# Workflows

This directory holds the app's ByteChef workflows. The repository is their source of truth: change a file, then
apply it to ByteChef's DEVELOPMENT environment with the `bytechef` CLI. Commit everything here except
`dist/`.

- **Code workflows:** `<project>.ts` (or `.py`), one project per file, compiled to `dist/` with
  `npm run build:workflows` and deployed with `bytechef automation project deploy`. An app that ships with such a
  project is created after its first deploy, with `bytechef automation app create --project <id>`.
- **Visual workflows:** one directory per project, `<project>/`, holding one `<workflow>.json` per workflow (the
  workflow definition only) and `project.json`. The directory name becomes the project's name when apply
  creates the project.

## `<project>/project.json`

Committed. It ties the files to one ByteChef host's DEVELOPMENT environment:

```json
{
    "bytechefUrl": "http://localhost:8080",
    "environment": "DEVELOPMENT",
    "projectId": 12,
    "workflows": {
        "orders.json": {"workflowUuid": "1f0c...", "kind": "API_ENDPOINT"}
    }
}
```

- Before the first apply, write only the `kind` of each workflow file:
  `{"workflows": {"orders.json": {"kind": "API_ENDPOINT"}}}`. `kind` is `API_ENDPOINT`, `SCHEDULED` or
  `APP_CALLABLE`; leave it out for a workflow without one.
- The first apply takes `--project-id <id>`, the project `bytechef automation app create` printed, so the workflows and
  the app are in one project. Without it the apply creates a new project in the workspace given with `--workspace-id`,
  and refuses a name that workspace already has.
- `bytechef automation workflow apply` writes `bytechefUrl`, `environment` and `projectId` on that first apply, and each
  `workflowUuid` when it creates a workflow. Never edit these by hand, except as a command's message tells you to.
- A workflow is addressed by its uuid, which never changes; its DRAFT's id changes on every publish and is never
  written here (`applied.json` records it).

## `.bytechef/applied.json`

Git-ignored, at the repository root (the nearest directory above this one that holds `.git`). It is this checkout's
apply state: per workflow uuid, the DRAFT's id and the version this checkout last applied, exported or published.

```json
{"workflows": {"1f0c...": {"version": 4, "workflowId": "9a3e..."}}}
```

The CLI reads and writes it; never edit it by hand. Each apply sends the recorded DRAFT id and version, and ByteChef
refuses the save when the workflow changed since then (an edit made in ByteChef) or the project was published since
(a publish gives the DRAFT a new id and restarts its version), so such an edit is never overwritten silently;
`project publish` makes the same check before it publishes. A fresh clone has no `applied.json`, and an entry without a
DRAFT id counts as none: the first apply onto an existing workflow stops so a person can decide whether to take the
ByteChef version (`bytechef automation workflow export`) or replace it (`--replace`).

Both files are written through a temporary file and renamed, so a failed write leaves the previous content. When two
applies run at once in one repository, the last one to write `applied.json` wins. That fails safe: a version the file
lost makes a later apply report a version conflict instead of overwriting anything.
