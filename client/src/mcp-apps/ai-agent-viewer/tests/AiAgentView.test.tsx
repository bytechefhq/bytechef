import {render, screen, within} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import AiAgentView from '../AiAgentView';
import {extractAiAgentData} from '../extractAiAgentData';
import {SAMPLE_AI_AGENT} from '../fixtures/sampleAiAgent';

describe('extractAiAgentData', () => {
    it('reads the shaped agent and defaults the missing parts', () => {
        expect(
            extractAiAgentData({
                channels: [{channelType: 'chat', id: 1}, {id: 2}],
                model: {model: 'gpt-5', provider: 'openAi'},
                name: 'helper',
                tools: [{actionName: 'get', componentName: 'httpClient', id: 3, requiresApproval: true}],
            })
        ).toEqual({
            approvalGate: false,
            approvalTool: false,
            channels: [{channelType: 'chat', id: 1}],
            chatMemory: false,
            description: undefined,
            id: undefined,
            instructions: undefined,
            knowledgeBases: [],
            lastPublishedVersion: 0,
            model: {model: 'gpt-5', provider: 'openAi'},
            name: 'helper',
            skills: [],
            subAgents: [],
            title: undefined,
            tools: [{actionName: 'get', componentName: 'httpClient', id: 3, requiresApproval: true}],
            unpublishedChanges: false,
        });
    });

    it('rejects content without an agent name', () => {
        expect(extractAiAgentData(undefined)).toBeUndefined();
        expect(extractAiAgentData({error: 'not found'})).toBeUndefined();
    });
});

describe('AiAgentView', () => {
    it('renders the agent configuration', () => {
        render(<AiAgentView data={SAMPLE_AI_AGENT} />);

        expect(screen.getByRole('heading', {name: 'Support Agent'})).toBeInTheDocument();
        expect(screen.getByText('supportAgent')).toBeInTheDocument();
        expect(screen.getByText('Published v3')).toBeInTheDocument();
        expect(screen.getByText('Unpublished changes')).toBeInTheDocument();
        expect(screen.getByText('anthropic / claude-sonnet-4-5')).toBeInTheDocument();
        expect(screen.getByText(/Always look up the customer/)).toBeInTheDocument();

        const tools = screen.getByRole('region', {name: 'Tools (2)'});

        expect(within(tools).getAllByRole('listitem')).toHaveLength(2);
        expect(within(tools).getByText('zendesk')).toBeInTheDocument();
        expect(within(tools).getByText('Requires approval')).toBeInTheDocument();

        expect(screen.getByText('slack')).toBeInTheDocument();
        expect(screen.getByText('Skill #4')).toBeInTheDocument();
        expect(screen.getByText('Knowledge base #12')).toBeInTheDocument();
        expect(screen.queryByRole('region', {name: 'Sub-agents'})).not.toBeInTheDocument();
        expect(screen.getByText('Chat memory')).toBeInTheDocument();
        expect(screen.getByText('Approval gate')).toBeInTheDocument();
    });

    it('shows the permissions of an MCP server', () => {
        render(
            <AiAgentView
                data={{
                    ...SAMPLE_AI_AGENT,
                    tools: [
                        {
                            componentName: 'mcpClient',
                            permissionsSummary: 'Read-only: Allow, Write: Ask first',
                            requiresApproval: false,
                        },
                    ],
                }}
            />
        );

        expect(screen.getByText('Read-only: Allow, Write: Ask first')).toBeInTheDocument();
    });

    it('renders an empty, unpublished agent', () => {
        render(
            <AiAgentView
                data={{
                    ...SAMPLE_AI_AGENT,
                    approvalGate: false,
                    channels: [],
                    chatMemory: false,
                    description: undefined,
                    instructions: undefined,
                    knowledgeBases: [],
                    lastPublishedVersion: 0,
                    model: undefined,
                    skills: [],
                    title: undefined,
                    tools: [],
                    unpublishedChanges: false,
                }}
            />
        );

        expect(screen.getByRole('heading', {name: 'supportAgent'})).toBeInTheDocument();
        expect(screen.getByText('Not published')).toBeInTheDocument();
        expect(screen.getByText('No model configured')).toBeInTheDocument();
        expect(screen.getByText('No instructions')).toBeInTheDocument();
        expect(screen.getByText('No tools')).toBeInTheDocument();
        expect(screen.queryByRole('region', {name: 'Capabilities'})).not.toBeInTheDocument();
    });
});
