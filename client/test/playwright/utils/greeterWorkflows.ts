import {type WorkflowDefinitionType} from './deploymentUtils';

const greeterWorkflow = (label: string, trigger: Record<string, unknown>): WorkflowDefinitionType => ({
    description: '',
    inputs: [],
    label,
    tasks: [{label: 'Greeting', name: 'var_1', parameters: {type: 'STRING', value: 'hello'}, type: 'var/v1/set'}],
    triggers: [{name: 'trigger_1', ...trigger}],
});

export const apiGreeterWorkflow = (label: string) =>
    greeterWorkflow(label, {label: 'API request', type: 'apiPlatform/v1/newApiRequest'});

export const webhookGreeterWorkflow = (label: string) =>
    greeterWorkflow(label, {
        label: 'Webhook',
        parameters: {csrfCheck: false},
        type: 'webhook/v1/autoRespondWithHTTP200',
    });
