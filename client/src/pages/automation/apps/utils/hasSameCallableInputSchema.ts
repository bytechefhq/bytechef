import {WORKFLOW_CALL_TRIGGER_TYPE} from '@/pages/automation/project-deployments/components/agent-deployment-channel-list/AgentDeploymentChannelList';
import {Workflow} from '@/shared/middleware/automation/configuration';
import isEqual from 'react-fast-compare';

const getCallableInputSchema = (workflow: Workflow): unknown => {
    const workflowCallTrigger = workflow.triggers?.find((trigger) => trigger.type === WORKFLOW_CALL_TRIGGER_TYPE);

    const inputSchema = workflowCallTrigger?.parameters?.inputSchema;

    if (typeof inputSchema !== 'string') {
        return inputSchema ?? null;
    }

    if (!inputSchema.trim()) {
        return null;
    }

    try {
        return JSON.parse(inputSchema);
    } catch {
        return inputSchema;
    }
};

const hasSameCallableInputSchema = (firstWorkflow: Workflow, secondWorkflow: Workflow) =>
    isEqual(getCallableInputSchema(firstWorkflow), getCallableInputSchema(secondWorkflow));

export default hasSameCallableInputSchema;
