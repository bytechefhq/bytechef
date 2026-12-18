# Template pages: read-only steps canvas - Design

Status: approved, 2026-12-17. Client only, except for one added GraphQL field: `WorkflowTask.disabled`.

## Intent

The template pages preview a workflow with the full workflow editor in read-only mode. It shows no True/False labels
and cannot be panned there. The Workflows page (not yet merged) has a lighter drawing made for reading,
`WorkflowStepsCanvas`. The template pages use that drawing, from a shared folder the Workflows page can import later.

## Goals

- `ProjectTemplateDetail`, `ProjectTemplate` and `WorkflowTemplate` preview workflows with the steps canvas.
- **Agents:** a step that runs cluster elements (model, memory, tools, subagents) is a taller card with a row of app
  icons: the model first, then the rest in declared order, nested elements after their parent. An app appears once; its
  tooltip and screen reader text name its operations. Icons that do not fit become `+N`.
- **Graphs:** a transition to a step that is already drawn becomes a short lane labelled `→ <step title>`. It never joins
  the step after the graph. When the steps of a graph only lead to each other, the step after it is reached by a line
  past them.
- **Disabled steps:** the server lists every step with `disabled`, so the template queries need a server that has the
  field.
- **Step count:** excludes the trigger, which the header names separately.
- **Every workflow is drawn from scratch.** No card carries over from the workflow shown before. Cards appear in place,
  top to bottom, in under half a second. Cards move only within one workflow, for "Fit to view" or a width change.
  With reduced motion everything appears at once.

- **Step details** (added 2026-12-17). The card shows what a condition checks and when a schedule runs in place of the
  app's name. Pointing at a card, focusing it or tapping it opens a panel with the author's description, the condition or
  schedule, the steps its data comes from, and an agent's models and tools by name. The card under the
  pointer is tinted and outlined at once. While the panel is open, the connections from the steps its data comes from
  turn blue, with a dot at both ends; steps they only pass stay neutral. Data pills read as their last part, or as their step's title for a whole output.
  Only conditions, schedules and model names are read from parameters: a shared workflow can hold private addresses or
  keys in the others.

## Non-goals

- Executions and deployments keep the old view. The editor is not changed.
- Free zoom, and real lines for a graph's backward transitions.
- The Workflows page itself: it is not merged yet and adopts the shared code later.

## Approaches

1. **A shared copy with the additions made there (chosen).** The Workflows page gets them when it switches.
2. Import from `pages/automation/workflows`: not possible, that code is not merged.
3. Improve the old editor's preview: stays heavy, and executions and deployments share it.

## Structure

`client/src/shared/components/workflow-steps/`

| File | Responsibility |
| --- | --- |
| `types.ts` | `ComponentDefinitionsByNameType` |
| `components/WorkflowStepsCanvas.tsx` | The drawing, its scrolling, dragging and controls |
| `components/WorkflowStepApps.tsx` | The icon row of an agent's card |
| `components/WorkflowStepDetails.tsx` | The panel with a step's details |
| `hooks/useStepDetails.ts` | Which step shows its details, with the delays |
| `hooks/useStepsMotion.ts` | Appearance and movement, outside React |
| `utils/stepDetails.ts` | Conditions, schedules and data pills in words |
| `utils/workflowOperations.ts` | Operation names; search stays with the Workflows page |
| `utils/workflowSteps.ts` | Workflow to steps, lanes and apps; step count |
| `utils/workflowStepsLayout.ts` | Positions and connection paths |

`stepSlots.ts` is left out: its only purpose was to carry cards over between workflows.
