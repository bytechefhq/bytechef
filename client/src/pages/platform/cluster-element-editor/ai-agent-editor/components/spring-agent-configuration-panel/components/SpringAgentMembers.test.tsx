import {render, screen, within} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {useWorkflowDataStoreMock, useWorkflowEditorStoreMock} = vi.hoisted(() => ({
    useWorkflowDataStoreMock: vi.fn(),
    useWorkflowEditorStoreMock: vi.fn(),
}));

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowDataStore', () => ({default: useWorkflowDataStoreMock}));

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowEditorStore', () => ({
    default: useWorkflowEditorStoreMock,
}));

vi.mock('@/shared/queries/platform/workflowTestConfigurations.queries', () => ({
    useGetWorkflowTestConfigurationConnectionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({useEnvironmentStore: () => 1}));

vi.mock(
    '@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-configuration-panel/components/AiAgentTool',
    () => ({default: ({tool}: {tool: {name: string}}) => <div>{`element ${tool.name}`}</div>})
);

vi.mock(
    '@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-configuration-panel/components/AiAgentToolDropdownMenu',
    () => ({default: ({tool}: {tool: {name: string}}) => <div>{`menu ${tool.name}`}</div>})
);

vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodesPopoverMenu', () => ({
    default: ({
        children,
        clusterElementType,
        sourceNodeId,
    }: {
        children: ReactNode;
        clusterElementType: string;
        sourceNodeId: string;
    }) => <div data-testid={`add ${clusterElementType} to ${sourceNodeId}`}>{children}</div>,
}));

import SpringAgentMembers from './SpringAgentMembers';

const clusterElements = {
    agents: [
        {
            clusterElements: {
                model: {name: 'openAi_1', type: 'openAi/v1/model'},
                tools: [{name: 'slack_1', type: 'slack/v1/sendMessage'}],
            },
            label: 'Triage',
            name: 'agent_1',
            type: 'springAgent/v1/agent',
        },
        {
            clusterElements: {guardrails: [{name: 'pii_1', type: 'guardrails/v1/pii'}]},
            label: 'Check',
            name: 'guardrail_1',
            type: 'springAgent/v1/guardrail',
        },
        {
            clusterElements: {agents: [{label: 'Writer', name: 'agent_2', type: 'springAgent/v1/agent'}]},
            label: 'Both',
            name: 'parallel_1',
            type: 'springAgent/v1/parallel',
        },
    ],
};

const renderMembers = (elements: unknown) => {
    useWorkflowEditorStoreMock.mockImplementation((selector: (state: unknown) => unknown) =>
        selector({rootClusterElementNodeData: {clusterElements: elements, workflowNodeName: 'springAgent_1'}})
    );

    render(<SpringAgentMembers />);
};

describe('SpringAgentMembers', () => {
    beforeEach(() => {
        useWorkflowDataStoreMock.mockImplementation((selector: (state: unknown) => unknown) =>
            selector({componentDefinitions: [], workflow: {id: 'workflow-1'}})
        );
    });

    it('asks for a first agent', () => {
        renderMembers({});

        expect(screen.getByText(/No agents added yet/)).toBeInTheDocument();
        expect(screen.getByTestId('add agents to springAgent_1')).toBeInTheDocument();
    });

    it('shows the model and the tools of an agent', () => {
        renderMembers(clusterElements);

        const triage = within(screen.getByRole('group', {name: 'Triage'}));

        expect(triage.getByText('element openAi_1')).toBeInTheDocument();
        expect(triage.getByText('element slack_1')).toBeInTheDocument();
        expect(triage.getByTestId('add tools to agent_1')).toBeInTheDocument();
        expect(triage.queryByTestId('add model to agent_1')).not.toBeInTheDocument();
    });

    it('shows the guardrails of a guardrail step, which takes no tools', () => {
        renderMembers(clusterElements);

        const check = within(screen.getByRole('group', {name: 'Check'}));

        expect(check.getByText('element pii_1')).toBeInTheDocument();
        expect(check.getByTestId('add guardrails to guardrail_1')).toBeInTheDocument();
        expect(check.queryByTestId('add tools to guardrail_1')).not.toBeInTheDocument();
    });

    it('nests the agents of a group', () => {
        renderMembers(clusterElements);

        const both = within(screen.getByRole('group', {name: 'Both'}));

        expect(both.getByTestId('add agents to parallel_1')).toBeInTheDocument();
        expect(both.getByRole('group', {name: 'Writer'})).toBeInTheDocument();
        expect(both.getByTestId('add model to agent_2')).toBeInTheDocument();
    });
});
