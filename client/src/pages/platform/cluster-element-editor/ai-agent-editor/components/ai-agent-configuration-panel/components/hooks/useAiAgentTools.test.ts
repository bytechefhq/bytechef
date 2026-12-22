import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {useWorkflowDataStoreMock, useWorkflowEditorStoreMock} = vi.hoisted(() => ({
    useWorkflowDataStoreMock: vi.fn(),
    useWorkflowEditorStoreMock: vi.fn(),
}));

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowDataStore', () => ({
    default: useWorkflowDataStoreMock,
}));

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowEditorStore', () => ({
    default: useWorkflowEditorStoreMock,
}));

vi.mock('@/shared/queries/platform/workflowTestConfigurations.queries', () => ({
    useGetWorkflowTestConfigurationConnectionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: () => 1,
}));

import useAiAgentTools from './useAiAgentTools';

const rootClusterElementNodeData = {
    clusterElements: {
        tools: [
            {name: 'grepTool_1', type: 'aiAgentUtils/v1/grepTool'},
            {
                clusterElements: {
                    approvalChannels: [{name: 'slackChannel_1', type: 'slack/v1/approvalChannel'}],
                    tools: [{name: 'deleteRecord_1', type: 'example/v1/deleteRecord'}],
                },
                name: 'approvalToolGate_1',
                parameters: {name: 'Destructive'},
                type: 'aiAgentUtils/v1/approvalToolGate',
            },
        ],
    },
    workflowNodeName: 'aiAgent_1',
};

describe('useAiAgentTools', () => {
    beforeEach(() => {
        useWorkflowEditorStoreMock.mockImplementation((selector: (state: unknown) => unknown) =>
            selector({rootClusterElementNodeData})
        );

        useWorkflowDataStoreMock.mockImplementation((selector: (state: unknown) => unknown) =>
            selector({componentDefinitions: [], workflow: {id: 'workflow-1'}})
        );
    });

    it('keeps an ungated tool out of every group', () => {
        const {result} = renderHook(() => useAiAgentTools());

        expect(result.current.tools.map((tool) => tool.name)).toEqual(['grepTool_1']);
    });

    it('groups a gate with its gated tools and channels', () => {
        const {result} = renderHook(() => useAiAgentTools());

        expect(result.current.toolGroups).toHaveLength(1);

        const [toolGroup] = result.current.toolGroups;

        expect(toolGroup.label).toBe('Destructive');
        expect(toolGroup.name).toBe('approvalToolGate_1');
        expect(toolGroup.tools.map((tool) => tool.name)).toEqual(['deleteRecord_1']);
        expect(toolGroup.channels.map((channel) => [channel.name, channel.clusterElementType])).toEqual([
            ['slackChannel_1', 'approvalChannels'],
        ]);
        expect(toolGroup.tool).toMatchObject({
            componentName: 'aiAgentUtils',
            label: 'approvalToolGate_1',
            name: 'approvalToolGate_1',
            operationName: 'approvalToolGate',
            type: 'aiAgentUtils/v1/approvalToolGate',
        });
    });

    it("reads a gate's tools and channels from extensions, the shape of a workflow loaded from the server", () => {
        useWorkflowEditorStoreMock.mockImplementation((selector: (state: unknown) => unknown) =>
            selector({
                rootClusterElementNodeData: {
                    clusterElements: {
                        tools: [
                            {
                                extensions: {
                                    clusterElements: {
                                        approvalChannels: [{name: 'slack_1', type: 'slack/v1/approvalChannel'}],
                                        tools: [{name: 'deleteRecord_2', type: 'airtable/v1/deleteRecord'}],
                                    },
                                },
                                name: 'approvalToolGate_3',
                                parameters: {name: 'Loaded'},
                                type: 'aiAgentUtils/v1/approvalToolGate',
                            },
                        ],
                    },
                    workflowNodeName: 'aiAgent_1',
                },
            })
        );

        const {result} = renderHook(() => useAiAgentTools());

        const [toolGroup] = result.current.toolGroups;

        expect(toolGroup.tools.map((tool) => tool.name)).toEqual(['deleteRecord_2']);
        expect(toolGroup.channels.map((channel) => [channel.name, channel.clusterElementType])).toEqual([
            ['slack_1', 'approvalChannels'],
        ]);
    });

    it('reports a gate with no channels so the panel can show the chat default', () => {
        useWorkflowEditorStoreMock.mockImplementation((selector: (state: unknown) => unknown) =>
            selector({
                rootClusterElementNodeData: {
                    clusterElements: {
                        tools: [
                            {
                                clusterElements: {tools: []},
                                name: 'approvalToolGate_2',
                                parameters: {},
                                type: 'aiAgentUtils/v1/approvalToolGate',
                            },
                        ],
                    },
                    workflowNodeName: 'aiAgent_1',
                },
            })
        );

        const {result} = renderHook(() => useAiAgentTools());

        const [toolGroup] = result.current.toolGroups;

        expect(toolGroup.channels).toEqual([]);
        expect(toolGroup.label).toBe('approvalToolGate_2');
    });
});
