import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {clearAllWorkflowMutations} from '@/pages/platform/workflow-editor/utils/workflowMutationGuard';
import {Workflow} from '@/shared/middleware/platform/configuration';
import {ClusterElementItemType, ClusterElementsType, NodeDataType} from '@/shared/types';
import {mockScrollIntoView, render, resetAll, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {afterEach, beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import {markNewMcpElement} from '../../utils/newMcpElements';
import McpToolPermissionsTab from '../McpToolPermissionsTab';

const hoisted = vi.hoisted(() => ({getDefinition: vi.fn(), useTools: vi.fn()}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useWorkflowNodeMcpClientToolsQuery: hoisted.useTools,
}));

vi.mock('@/shared/middleware/platform/configuration', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/platform/configuration')>()),
    ClusterElementDefinitionApi: class {
        getComponentClusterElementDefinition = hoisted.getDefinition;
    },
}));

const NOTICE =
    'Tools set to Ask first are not available to the agent, because this element is not in an approval gate.';

const ALLOW_ALL = {
    knownReadOnlyTools: ['search'],
    readOnlyToolsPermission: 'allow',
    toolFilterType: 'permissions',
    writeToolsPermission: 'allow',
};

const ASK_WRITE = {...ALLOW_ALL, writeToolsPermission: 'ask'};

const getMcpClient = (parameters: Record<string, unknown>): ClusterElementItemType => ({
    label: 'Notion',
    name: 'mcpClient_1',
    parameters,
    type: 'mcpClient/v1/mcpTools',
});

const mutate = vi.fn();

const getSavedDefinition = (call: number) => JSON.parse(mutate.mock.calls[call][0].workflow.definition);

const getSavedTools = (call: number) => getSavedDefinition(call).tasks[0].clusterElements.tools;

const settle = (call: number, error?: Error) => {
    const [{id, workflow}, callbacks] = mutate.mock.calls[call];

    if (error) {
        callbacks.onError(error);
    } else {
        callbacks.onSuccess({
            ...useWorkflowDataStore.getState().workflow,
            definition: workflow.definition,
            id,
            version: call + 2,
        });
    }

    callbacks.onSettled();
};

const getCurrentParameters = () => useWorkflowNodeDetailsPanelStore.getState().currentNode?.parameters;

const renderTab = (parameters: Record<string, unknown>, clusterElements?: ClusterElementsType, readOnly?: boolean) => {
    const agentClusterElements = clusterElements ?? {tools: [getMcpClient(parameters)]};

    const agent = {
        clusterElements: agentClusterElements,
        clusterRoot: true,
        name: 'aiAgent_1',
        type: 'aiAgent/v1/chat',
    };

    useWorkflowDataStore.setState({
        nodes: [],
        workflow: {
            definition: JSON.stringify({
                tasks: [{clusterElements: agentClusterElements, name: agent.name, type: agent.type}],
            }),
            id: 'workflow-1',
            nodeNames: ['aiAgent_1'],
            tasks: [agent],
            version: 1,
        } as unknown as Workflow & {nodeNames: string[]},
    });

    useWorkflowEditorStore.setState({
        rootClusterElementNodeData: {
            ...agent,
            componentName: 'aiAgent',
            workflowNodeName: 'aiAgent_1',
        } as NodeDataType,
    });

    useWorkflowNodeDetailsPanelStore.setState({
        currentNode: {
            clusterElementType: 'tools',
            componentName: 'mcpClient',
            name: 'mcpClient_1',
            operationName: 'mcpTools',
            parameters,
            topLevelClusterRootId: 'aiAgent_1',
            workflowNodeName: 'mcpClient_1',
        } as NodeDataType,
    });

    render(
        <McpToolPermissionsTab
            connectionId={4}
            readOnly={readOnly}
            updateWorkflowMutation={{isPending: false, mutate} as never}
        />
    );
};

const choose = async (label: string, permission: string) => {
    await userEvent.click(screen.getByRole('combobox', {name: label}));
    await userEvent.click(await screen.findByRole('option', {name: permission}));
};

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);

    mockScrollIntoView();
});

beforeEach(() => {
    clearAllWorkflowMutations();
    mutate.mockReset();

    hoisted.useTools.mockReturnValue({
        data: {
            workflowNodeMcpClientTools: [
                {name: 'search', readOnly: true},
                {name: 'send', readOnly: false},
            ],
        },
        error: null,
        isLoading: false,
    });

    hoisted.getDefinition.mockResolvedValue({
        properties: [
            {name: 'name', type: 'STRING'},
            {defaultValue: 1, name: 'approvalExpiresIn', type: 'INTEGER'},
            {defaultValue: 'DAYS', name: 'approvalExpiresInUnit', type: 'STRING'},
        ],
    });
});

afterEach(() => {
    vi.spyOn(console, 'error').mockRestore();

    resetAll();
});

describe('McpToolPermissionsTab', () => {
    it('lists the tools over the test connection of the element', () => {
        renderTab(ALLOW_ALL);

        expect(hoisted.useTools).toHaveBeenLastCalledWith(
            expect.objectContaining({
                clusterElementWorkflowNodeName: 'mcpClient_1',
                workflowId: 'workflow-1',
                workflowNodeName: 'aiAgent_1',
            }),
            expect.objectContaining({enabled: true, retry: false})
        );
    });

    it('saves every permission parameter in one update', async () => {
        renderTab(ALLOW_ALL);

        await choose('send', 'Block');

        expect(mutate).toHaveBeenCalledOnce();

        const parameters = {...ALLOW_ALL, toolPermissions: {send: 'block'}};

        expect(getSavedTools(0)).toEqual([getMcpClient(parameters)]);
        expect(getCurrentParameters()).toEqual(parameters);

        settle(0);

        expect(getCurrentParameters()).toEqual(parameters);
        expect(useWorkflowEditorStore.getState().rootClusterElementNodeData?.clusterElements).toEqual({
            tools: [getMcpClient(parameters)],
        });
    });

    it('keeps a change that follows another one before it is saved', async () => {
        renderTab(ALLOW_ALL);

        await choose('send', 'Block');
        await choose('Read-only tools', 'Block');

        expect(mutate).toHaveBeenCalledOnce();

        settle(0);

        expect(mutate).toHaveBeenCalledTimes(2);
        expect(getSavedTools(1)[0].parameters).toEqual({
            ...ALLOW_ALL,
            readOnlyToolsPermission: 'block',
            toolPermissions: {send: 'block'},
        });
    });

    it('goes back to the stored permissions when the save fails', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});

        renderTab(ALLOW_ALL);

        await choose('send', 'Block');

        settle(0, new Error('Conflict'));

        expect(getCurrentParameters()).toEqual(ALLOW_ALL);
    });

    it('stores the read-only tools of an element that has none stored, and does not repeat a failed save', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});

        const {knownReadOnlyTools, ...newParameters} = ASK_WRITE;

        markNewMcpElement('workflow-1', 'aiAgent_1', 'mcpClient_1');

        renderTab(newParameters);

        await waitFor(() => expect(mutate).toHaveBeenCalledOnce());

        expect(getSavedTools(0)[0].parameters).toEqual({...newParameters, knownReadOnlyTools});

        settle(0, new Error('Conflict'));

        await waitFor(() => expect(getCurrentParameters()).toEqual(newParameters));

        expect(mutate).toHaveBeenCalledOnce();
    });

    it('does not change an element that was not just added when its tools are listed', async () => {
        const {knownReadOnlyTools, ...storedParameters} = ASK_WRITE;

        renderTab(storedParameters);

        expect(mutate).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Update groups'}));

        expect(getSavedTools(0)[0].parameters).toEqual({...storedParameters, knownReadOnlyTools});
    });

    it('offers a gate only while a tool is on Ask first outside a gate', () => {
        renderTab(ALLOW_ALL);

        expect(screen.queryByText(NOTICE)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Add approval gate'})).not.toBeInTheDocument();
    });

    it('says nothing about Ask first in a gate', () => {
        renderTab(ASK_WRITE, {
            tools: [
                {
                    clusterElements: {tools: [getMcpClient(ASK_WRITE)]},
                    name: 'aiAgentUtils_1',
                    type: 'aiAgentUtils/v1/approvalToolGate',
                },
            ],
        });

        expect(screen.queryByText(NOTICE)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Add approval gate'})).not.toBeInTheDocument();
    });

    it('explains Ask first under a subagent, where a gate does not work', () => {
        renderTab(ASK_WRITE, {
            tools: [
                {
                    clusterElements: {
                        subagent: [
                            {
                                clusterElements: {tools: [getMcpClient(ASK_WRITE)]},
                                name: 'subagent_1',
                                type: 'aiAgentUtils/v1/subagent',
                            },
                        ],
                    },
                    name: 'taskTool_1',
                    type: 'aiAgentUtils/v1/taskTool',
                },
            ],
        });

        expect(screen.getByText(NOTICE)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Add approval gate'})).not.toBeInTheDocument();
    });

    it('puts the element in a new approval gate in one update', async () => {
        renderTab(ASK_WRITE, {
            tools: [{name: 'aiAgentUtils_1', type: 'aiAgentUtils/v1/grepTool'}, getMcpClient(ASK_WRITE)],
        });

        expect(screen.getByText(NOTICE)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Add approval gate'}));

        await waitFor(() => expect(mutate).toHaveBeenCalledOnce());

        const tools = [
            {name: 'aiAgentUtils_1', type: 'aiAgentUtils/v1/grepTool'},
            {
                clusterElements: {tools: [getMcpClient(ASK_WRITE)]},
                label: 'Approval gate',
                metadata: {},
                name: 'aiAgentUtils_2',
                parameters: {approvalExpiresIn: 1, approvalExpiresInUnit: 'DAYS', name: 'Approval gate'},
                type: 'aiAgentUtils/v1/approvalToolGate',
            },
        ];

        expect(getSavedTools(0)).toEqual(tools);

        settle(0);

        expect(useWorkflowEditorStore.getState().rootClusterElementNodeData?.clusterElements).toEqual({tools});
        expect(useWorkflowNodeDetailsPanelStore.getState().currentNode?.workflowNodeName).toBe('mcpClient_1');

        await waitFor(() => expect(screen.queryByText(NOTICE)).not.toBeInTheDocument());
    });

    it('adds the gate to the change that is still being saved', async () => {
        renderTab(ALLOW_ALL);

        await choose('send', 'Ask first');
        await userEvent.click(screen.getByRole('button', {name: 'Add approval gate'}));
        await waitFor(() => expect(hoisted.getDefinition).toHaveBeenCalled());

        settle(0);

        await waitFor(() => expect(mutate).toHaveBeenCalledTimes(2));

        expect(getSavedTools(1)[0].clusterElements.tools).toEqual([
            getMcpClient({...ALLOW_ALL, toolPermissions: {send: 'ask'}}),
        ]);
    });

    it('does not ask the server for the tools when the panel is read-only', () => {
        renderTab(ALLOW_ALL, undefined, true);

        expect(hoisted.useTools).toHaveBeenLastCalledWith(expect.anything(), expect.objectContaining({enabled: false}));
    });

    it('asks the server for the tools when the panel can be edited', () => {
        renderTab(ALLOW_ALL);

        expect(hoisted.useTools).toHaveBeenLastCalledWith(expect.anything(), expect.objectContaining({enabled: true}));
    });
});
