# claude-code-plugin

Skills that let Claude, Claude Code, Codex and other coding agents build ByteChef workflows and AI
Agents over the management MCP server, packaged as the `bytechef` Claude Code plugin.

## Layout

```
claude-code-plugin/
  bytechef/
    .claude-plugin/plugin.json      plugin manifest (name, version, description, author)
    skills/
      bytechef-ai-agents/SKILL.md         create, configure and publish an AI Agent
      bytechef-app-builder/SKILL.md       build an app from the create-bytechef-app template
      bytechef-code-workflow-builder/SKILL.md  write, save and publish JavaScript and Python code workflows
      bytechef-code-workflow/SKILL.md     write and deploy a code workflow
      bytechef-component/SKILL.md         scaffold and deploy a platform component
      bytechef-custom-component/SKILL.md  write and upload a custom component
      bytechef-embedded-automation-builder/SKILL.md  author and publish Embedded automation workflows
      bytechef-embedded-integration-builder/SKILL.md  author and publish Embedded integration workflows
      bytechef-mcp-setup/SKILL.md         connect a client to the management MCP server
      bytechef-viewers/SKILL.md           open workflows, data tables, files and sources in viewers
      bytechef-workflow-builder/SKILL.md  author, save, connect and publish a workflow
  plugin-tools/                     generator of the management MCP server's instructions
```

Each skill is a portable `SKILL.md`: a folder named after the skill, holding a Markdown file with YAML
frontmatter. The same files work as a Claude Code plugin skill, a Claude (claude.ai or desktop) skill
upload and a plain skills folder for other coding agents.

## Skill conventions

- **Name:** lowercase and hyphenated, matching the folder name (`bytechef-workflow-builder`).
- **Frontmatter:** `name`, `description` (with the phrases that should trigger the skill) and
  `transports`, which lists the surfaces the skill needs under `required:` and those it can use under
  `optional:`. `mcp` is the management MCP server; `cli` is the `bytechef` CLI; `local` is a shell and
  files on the user's machine.
- **Fences:** text that depends on specific MCP tools is wrapped in an HTML comment fence naming them:

  ```markdown
  <!-- transport: mcp uses: listProjects, createProject -->
  Call `listProjects` to find the project, or `createProject` to make one.
  <!-- /transport -->
  ```

  - Every `uses:` entry is a tool registered on the management MCP server of the branch the skill
    lands on.
  - `uses: general` marks guidance that applies whatever tools are registered.
  - A `cli` entry matches a `@Command(name = "...")` path under `cli/commands/**/*Command.java`.
  - A `local` fence needs no `uses:`.
  - An `edition: ee` attribute marks a fence that depends on an EE-only tool; the default is `ce`.
  - A fence never spans a markdown heading, fences never nest, and a fence body never mentions a tool
    named only in another fence, so each fence still reads correctly on its own.
- **Content:** guidance and the authoring loop, not parameter-by-parameter tool documentation. Tool
  parameters are described by the tools themselves.

Do not put example fence syntax inside a file under `bytechef/skills/`; it would be read as a real
fence.

## Packaging

One command builds every client's output from these sources:

```bash
sh claude-code-plugin/package.sh [outDir]
```

`outDir` defaults to `build/claude-code-plugin` and receives:

- `claude-code/bytechef/`: the plugin directory, also installable from the repository with
  `/plugin marketplace add` through `.claude-plugin/marketplace.json` at the repository root;
- `claude/<skill>.zip`: one zip per skill for upload to Claude, with the skill folder at the zip root;
- `agents/skills/`: a copy of all skill folders for Codex and other coding agents, plus MCP
  configuration snippets.

## Regenerating the MCP instructions

`server/libs/ai/ai-mcp/ai-mcp-server/src/main/resources/bytechef/mcp-instructions.md` is generated
from the `mcp` fences and committed. It is not wired into `compileJava` — regenerate it by hand after
editing a skill's `mcp` fences:

```bash
./gradlew :claude-code-plugin:plugin-tools:generateMcpInstructions
```

## The drift gate

`PluginSkillTagDriftIntTest` (`server/apps/server-app/src/test/java/com/bytechef/ai/mcp/server/config/`)
fails `./gradlew check` (and `./gradlew testIntegration`) when a skill's tags drift from reality: an
`mcp`/`cli` `uses:` entry that names something that doesn't exist, an `edition: ee` fence naming a
tool absent from the CE+EE inventory, a fence whose transport isn't declared in its `SKILL.md`
frontmatter, a required transport with no fence exercising it, or a committed
`mcp-instructions.md` that no longer matches what the generator produces
(`McpInstructionsStalenessTest` in `claude-code-plugin/plugin-tools`, a plain unit test with no
Spring or Docker). If either fails, the fix is almost always: edit the skill, then run the
regeneration command above.
