import {type WorkflowDefinitionType} from './deploymentUtils';

const greeterWorkflow = (
    label: string,
    trigger: Record<string, unknown>,
    lastTasks: Record<string, unknown>[] = []
): WorkflowDefinitionType => ({
    description: '',
    inputs: [],
    label,
    tasks: [
        {label: 'Greeting', name: 'var_1', parameters: {type: 'STRING', value: 'hello'}, type: 'var/v1/set'},
        ...lastTasks,
    ],
    triggers: [{name: 'trigger_1', ...trigger}],
});

export const apiGreeterWorkflow = (label: string) =>
    greeterWorkflow(label, {label: 'API request', parameters: {request: {}}, type: 'apiPlatform/v1/newApiRequest'}, [
        {
            label: 'Response',
            name: 'responseToAPIRequest_1',
            parameters: {response: {}},
            type: 'apiPlatform/v1/responseToAPIRequest',
        },
    ]);

export const webhookGreeterWorkflow = (label: string) =>
    greeterWorkflow(label, {
        label: 'Webhook',
        parameters: {csrfCheck: false},
        type: 'webhook/v1/autoRespondWithHTTP200',
    });
