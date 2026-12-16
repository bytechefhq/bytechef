---
name: contributing
description: Use when preparing a contribution to ByteChef that will become a pull request to bytechefhq/bytechef - picking or filing the issue, branching from master in a fork, running the checks CI will run for the parts of the repo you touched, writing the PR description, and keeping APIs and docs in step. Covers client, server, docs, CLI and SDK changes. For building a component use component-builder; for the commits themselves use committing-conventions.
---

# Contribute a change to ByteChef

The path from an issue to a pull request that a maintainer can merge. The repo's `CLAUDE.md` holds the coding
rules and how to run the platform; this skill is the process around them.

## 1. Start from an issue

- Every PR links an issue on `bytechefhq/bytechef`. Find it first:
  `gh issue list --repo bytechefhq/bytechef --search "<words>" --state open`.
  Always pass `--repo bytechefhq/bytechef`: a fork clone has several remotes and `gh` may pick the wrong one.
- If there is none, ask the user before filing one. The templates in `.github/ISSUE_TEMPLATE/` are forms that
  `gh issue create` cannot fill, so match them by hand: title prefix and labels `[bug]: ` (`bug`),
  `[feature]: ` (`enhancement`), `[improve]: ` (`improve`), `[component]: ` (`backend`, `enhancement`,
  `workflow-component`), `[docs]: ` (`documentation`), `[regression]: ` (`regression`), and a body covering
  the form's fields.
- For a new feature or a breaking change, the PR template asks you to raise the issue and agree it with the
  maintainers before writing code. Say so to the user rather than starting a large change cold.
- Open component requests, the largest pool of ready work, are labelled `workflow-component`.

## 2. Branch

- Work in a fork. The base branch is **`master`**: pull requests target `master` and CI only runs for PRs into
  it. The old `develop` branch is no longer used.
- Branch name: `<issue number>-<short-kebab-description>`, for example `7930-component-builder-skill`.
- Start from an up-to-date `master` of `bytechefhq/bytechef`, not from your fork's possibly stale copy:

- Check the remotes first with `git remote -v`. If the clone came straight from `bytechefhq/bytechef`, `origin`
  is the main repo, not a fork: run `gh repo fork --remote`, which creates the fork, renames the main repo's
  remote to `upstream` and makes the fork `origin`.

```bash
git fetch upstream master
git switch -c <issue>-<description> upstream/master
```

- There is no CLA or DCO sign-off: contributions fall under the project licences.

## 3. Make the change

- Follow the rules in `CLAUDE.md` for the side you touch (Java formatting and naming, client ESLint rules, hook
  ordering, and so on). They are what review checks first. Java files under `server/ee/` take the Enterprise
  licence header and an `@version ee` Javadoc tag instead of the Apache header, and sit in a `com.bytechef.ee` package.
  The module dependency rules in `CLAUDE.md` (which modules may depend on which) are checked by the build.
- Add tests with the change: JUnit (and an `*IntTest` with Testcontainers where it needs a database or broker)
  on the server; Vitest on the client, in a `tests/` folder next to the code as most of the client does.
- Multi-step changes have their own guides; use them instead of improvising:
  - new or changed component: the `component-builder` skill
  - `openapi.yaml`: `.claude/rules/openapi.md` (regenerate right after every edit)
  - Liquibase migrations: `.claude/rules/migrations.md`
  - GraphQL schema or operations, task dispatchers: the matching sections of `CLAUDE.md`

## 4. Keep APIs and docs in step

- **APIs.** If you change a REST endpoint, GraphQL schema, public SDK (`sdks/`) or component definition, keep it
  backward compatible: add rather than rename or remove. A saved workflow refers to components, actions and
  properties by name, so renaming one breaks existing users. If a break is unavoidable, say so in the PR under
  "Breaking change" with what users must do.
- **Docs.** User-facing behaviour changes need a docs update in the same PR. The docs site source is
  `docs/content/docs/`. Component reference pages there are generated: edit the component's
  `src/main/resources/README.mdx`, `connection.mdx` or `<action>.mdx` and run `generateDocumentation`, never the
  generated page.

## 5. Run what CI will run

CI (`.github/workflows/build_pull_request.yml`) has jobs for five areas only and runs each one only when the PR
touches its paths. Run the same locally first, scoped as narrowly as you can. If this table and the workflow
file disagree, the workflow file wins.

| You touched                    | Run locally                                                                                         |
|--------------------------------|-----------------------------------------------------------------------------------------------------|
| `server/**`                    | `./gradlew spotlessApply`, then `./gradlew :<module path>:check` for each module you changed. `check` includes integration tests (Testcontainers), so Docker must be running |
| `client/**`                    | `cd client && npm run format && npm run check && npm run build`                                    |
| `sdks/api/typescript/**`       | `npm ci && npm run build` in that folder, then the client checks, which build against it           |
| `sdks/frontend/embedded/**`    | `npm ci` in `sdks/frontend/embedded`, then `npm run lint && npm run typecheck && npm run test -- --run` in its `library/` |
| `cli/**`                       | `./gradlew -p cli build`                                                                            |
| `sdks/backend/java/**`         | `./gradlew :sdks:backend:java:<module>:check` (no CI job covers it)                                |
| `docs/**`                      | `cd docs && npm install && npm run build` to catch broken MDX (no CI job covers it)                |

Changes to `docs/`, `sdks/backend/`, `.github/`, `buildSrc/` or the root build files get no CI job at all: your
local run is the only check. On the covered areas CI runs `./gradlew check` over all of `server/` and
`npm run check` + `npm run build` over all of `client/`, plus SonarCloud. Maintainers will not merge a PR whose
checks fail, so fix failures rather than explaining them away.

If a Gradle build fails in a way that makes no sense, run `./gradlew --stop` and try again before investigating.

## 6. Commit

Use the `committing-conventions` skill. In short: subject `<issue> <Description>` for server changes,
`<issue> client - <Description>` for client changes and `<issue> docs - <Description>` for docs changes;
client and server never in one commit; generated files in their own commit; files staged by path; no AI
attribution trailers such as `Co-Authored-By`.

PRs are rebase-merged: every commit lands on `master` exactly as written. So each commit, including later
review fixes, needs a full subject in that format, never "Address review" or "fix".

## 7. Open the pull request

Push the branch to your fork and open the PR against `bytechefhq/bytechef` `master`. The PR title is the
subject of the main commit, issue number first:

```bash
git push -u origin <branch>
gh pr create --repo bytechefhq/bytechef --base master --head <fork-owner>:<branch> --title "<issue> <Description>" --body-file <file>
```

Ask the user before pushing or opening the PR: both are visible to others.

Fill in `.github/pull_request_template.md` and delete its quoted guidance lines:

- **Description:** what changed and why, and `Fixes #<issue>` so the issue closes when the PR merges.
- **Type of change:** keep only the lines that apply (bug fix, new feature, new connector, breaking change,
  needs a docs update).
- **How has this been tested:** the tests you added and anything you checked by hand in the running app, with
  steps a reviewer can repeat.
- **Checklist:** tick only what is true.

Keep one concern per PR. An unrelated fix found on the way gets its own branch and PR.

## 8. After opening

- On a first PR from a fork, GitHub may hold the CI run until a maintainer approves it. Tell the user so
  instead of waiting for checks that have not started.
- Fix CI failures with new commits on the same branch, each with a full subject (see step 6).
- Read what the bots post on the PR (SonarQube Cloud, GitGuardian, security and Copilot reviews) as well as
  maintainers' comments. Answer in the thread and push fixes as new commits. Do not force-push over a branch a
  reviewer is reading unless they ask for a rebase.
- Questions for the maintainers go on the issue, or on Discord (link in `CONTRIBUTING.md`).
