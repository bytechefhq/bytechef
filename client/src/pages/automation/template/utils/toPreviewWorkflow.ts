import {WorkflowTemplateQuery} from '@/shared/middleware/graphql';
import {Workflow} from '@/shared/middleware/platform/configuration';

type TemplateWorkflowType = NonNullable<WorkflowTemplateQuery['workflowTemplate']>['workflow'];

/**
 * Converts a template's workflow, as GraphQL returns it for both workflow and project templates, into the read-only
 * {@link Workflow} the preview canvas renders. GraphQL sends absent values as null where the canvas expects undefined.
 */
export const toPreviewWorkflow = (templateWorkflow: TemplateWorkflowType): Workflow => ({
    description: templateWorkflow.description ?? undefined,
    label: templateWorkflow.label,
    tasks: templateWorkflow.tasks.map((task) => ({
        ...task,
        description: task.description ?? undefined,
        label: task.label ?? undefined,
        node: task.node ?? undefined,
    })),
    triggers: templateWorkflow.triggers.map((trigger) => ({
        ...trigger,
        description: trigger.description ?? undefined,
        label: trigger.label ?? undefined,
    })),
});
