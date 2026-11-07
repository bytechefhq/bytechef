import {WorkflowDefinitionI} from '../buildWidgetGraph';

export const SAMPLE_GRAPH_WORKFLOW_DEFINITION: WorkflowDefinitionI = {
    label: 'Sample: ticket triage graph',
    tasks: [
        {
            name: 'fetchTicket',
            parameters: {},
            type: 'httpClient/v1/get',
        },
        {
            name: 'triage',
            parameters: {
                nodes: [
                    {
                        name: 'classify',
                        parameters: {},
                        type: 'openAi/v1/ask',
                    },
                    {
                        name: 'reply',
                        parameters: {},
                        type: 'slack/v2/sendMessage',
                    },
                ],
                startNode: 'classify',
                transitions: [{condition: '${classify.urgent}', from: 'classify', to: 'reply'}],
            },
            type: 'graph/v1',
        },
        {
            name: 'closeTicket',
            parameters: {},
            type: 'httpClient/v1/post',
        },
    ],
};
