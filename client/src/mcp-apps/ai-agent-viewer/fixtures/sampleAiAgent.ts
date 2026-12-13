import {AiAgentDataI} from '../extractAiAgentData';

export const SAMPLE_AI_AGENT: AiAgentDataI = {
    approvalGate: true,
    approvalTool: false,
    channels: [
        {channelType: 'chat', id: 1},
        {channelType: 'slack', id: 2},
    ],
    chatMemory: true,
    description: 'Answers customer questions and opens support tickets.',
    id: 7,
    instructions: 'You are a friendly support agent.\nAlways look up the customer before answering.',
    knowledgeBases: [{id: 5, referenceId: 12}],
    lastPublishedVersion: 3,
    model: {model: 'claude-sonnet-4-5', provider: 'anthropic'},
    name: 'supportAgent',
    skills: [{id: 6, referenceId: 4}],
    subAgents: [],
    title: 'Support Agent',
    tools: [
        {actionName: 'search', componentName: 'hubspot', id: 3, requiresApproval: false},
        {actionName: 'createTicket', componentName: 'zendesk', id: 4, requiresApproval: true},
    ],
    unpublishedChanges: true,
};
