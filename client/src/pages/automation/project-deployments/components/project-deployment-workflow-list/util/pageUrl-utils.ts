export const getWorkflowExecutionId = (staticWebhookUrl: string) =>
    staticWebhookUrl.substring(staticWebhookUrl.lastIndexOf('/webhooks/') + '/webhooks/'.length);

export const getPageUrl = (type: 'form' | 'chats', environmentId?: number, staticWebhookUrl?: string) => {
    if (!staticWebhookUrl) {
        return '';
    }

    const workflowExecutionId = getWorkflowExecutionId(staticWebhookUrl);

    return `${type === 'chats' ? '/automation' : ''}/${type}${type === 'form' ? `/${environmentId}` : ''}/${workflowExecutionId}`;
};
