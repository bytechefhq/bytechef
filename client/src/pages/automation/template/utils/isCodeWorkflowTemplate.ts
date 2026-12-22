const CODE_WORKFLOW_TYPE_PREFIX = 'codeWorkflow/';

const containsCodeWorkflowOperation = (value: unknown): boolean => {
    if (Array.isArray(value)) {
        return value.some(containsCodeWorkflowOperation);
    }

    if (value === null || typeof value !== 'object') {
        return false;
    }

    const {type} = value as {type?: unknown};

    if (typeof type === 'string' && type.startsWith(CODE_WORKFLOW_TYPE_PREFIX)) {
        return true;
    }

    return Object.values(value).some(containsCodeWorkflowOperation);
};

export const isCodeWorkflowTemplate = (workflows: Array<{workflow: object}>): boolean =>
    workflows.some(({workflow}) => containsCodeWorkflowOperation(workflow));
