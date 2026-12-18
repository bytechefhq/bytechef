# Template steps canvas: Implementation Plan

**Spec:** `docs/superpowers/specs/2026-12-17-template-steps-canvas-design.md`

**Constraints:** the main checkout is only read; no push or PR without approval; client conventions from `CLAUDE.md`.

1. **Steps** (`workflowSteps.ts`, `workflowOperations.ts`): `WorkflowStepI.apps: {componentName, label}[]`,
   `WorkflowStepLaneI.endsHere?: boolean`, `getStepCount(workflowSteps): number`. Tests: model first, nested subagents,
   one entry per app, empty and null elements; graph join and loop back.
2. **Layout** (`workflowStepsLayout.ts`): `StepNodeI.height`, `getStepHeight(step)`. Tests: taller cards do not overlap
   the next row; a lane that ends here never joins the next step; a graph without open ends still leads to the next step.
3. **Canvas** (`WorkflowStepsCanvas.tsx`, `WorkflowStepApps.tsx`, `useStepsMotion.ts`): fresh drawing per workflow.
   Tests: the second workflow reuses no element and starts at its final positions; `+N`; app names for screen readers.
4. **Pages** (`WorkflowTemplatePreview.tsx`, `ProjectTemplateDetail.tsx`): swap the inside, count with `getStepCount`.
   Tests: preview loading and error, null values from GraphQL, nested steps in the count.
5. **Verify:** `npm run check`; condition, loop, agent, graph and large workflows on all three pages in light and dark,
   switching between workflows; main checkout fingerprint unchanged.
