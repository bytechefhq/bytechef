import {ComponentDefinition} from '@/shared/middleware/platform/configuration';
import {ActionDefinitionKeys} from '@/shared/queries/platform/actionDefinitions.queries';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowNodesPopoverMenuOperationList from '../WorkflowNodesPopoverMenuOperationList';

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureComponentUsed: vi.fn()}),
}));

vi.mock('../../providers/workflowEditorProvider', () => ({
    useWorkflowEditor: () => ({updateWorkflowMutation: {mutate: vi.fn()}}),
}));

const {editorStoreState, saveWorkflowDefinitionMock, workflowDataStoreState} = vi.hoisted(() => ({
    editorStoreState: {
        clusterRootComponentDefinitions: {} as Record<string, unknown>,
        rootClusterElementNodeData: undefined as Record<string, unknown> | undefined,
    },
    saveWorkflowDefinitionMock: vi.fn(),
    workflowDataStoreState: {
        definition: '{"tasks":[]}',
        nodes: [] as Array<{data: Record<string, unknown>; id: string}>,
    },
}));

vi.mock('../../stores/useWorkflowDataStore', () => {
    const getState = () => ({
        edges: [],
        nodes: workflowDataStoreState.nodes,
        setLatestComponentDefinition: vi.fn(),
        setWorkflow: vi.fn(),
        workflow: {definition: workflowDataStoreState.definition, id: 'workflow-1'},
    });

    return {
        default: Object.assign((selector: (state: Record<string, unknown>) => unknown) => selector(getState()), {
            getState,
        }),
    };
});

vi.mock('../../stores/useWorkflowEditorStore', () => {
    const getState = () => ({
        clusterRootComponentDefinitions: editorStoreState.clusterRootComponentDefinitions,
        rootClusterElementNodeData: editorStoreState.rootClusterElementNodeData,
        setRootClusterElementNodeData: vi.fn(),
    });

    return {
        default: Object.assign((selector: (state: Record<string, unknown>) => unknown) => selector(getState()), {
            getState,
        }),
    };
});

vi.mock('../../utils/saveWorkflowDefinition', () => ({
    default: saveWorkflowDefinitionMock,
}));

vi.mock('../../stores/useWorkflowNodeDetailsPanelStore', () => ({
    default: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({
            currentNode: undefined,
            setCurrentNode: vi.fn(),
            setWorkflowNodeDetailsPanelOpen: vi.fn(),
            workflowNodeDetailsPanelOpen: false,
        }),
}));

function renderOperationList(queryClient: QueryClient, componentDefinition: ComponentDefinition) {
    return render(
        (
            <QueryClientProvider client={queryClient}>
                <WorkflowNodesPopoverMenuOperationList
                    componentDefinition={componentDefinition}
                    setPopoverOpen={vi.fn()}
                    sourceNodeId="placeholder-1"
                />
            </QueryClientProvider>
        ) as ReactNode
    );
}

describe('WorkflowNodesPopoverMenuOperationList operations', () => {
    beforeEach(() => {
        editorStoreState.clusterRootComponentDefinitions = {};
        editorStoreState.rootClusterElementNodeData = undefined;
        workflowDataStoreState.definition = '{"tasks":[]}';
        workflowDataStoreState.nodes = [];
        saveWorkflowDefinitionMock.mockReset();
    });

    describe('a component with several operations of which only one has channels', () => {
        const waitComponentDefinition = {
            actionClusterElementTypes: {afterTimeInterval: [], askAndWait: ['APPROVAL_CHANNELS']},
            actions: [
                {description: 'Waits for a time', name: 'afterTimeInterval', title: 'After Time Interval'},
                {description: 'Asks people and waits', name: 'askAndWait', title: 'Ask and Wait'},
            ],
            clusterElement: false,
            clusterElements: [],
            clusterRoot: true,
            icon: '<svg/>',
            name: 'wait',
            title: 'Wait',
            triggers: [],
            version: 1,
        } as unknown as ComponentDefinition;

        async function addOperation(componentDefinition: ComponentDefinition, title: string, operationName: string) {
            const queryClient = new QueryClient();

            queryClient.setQueryData(
                ActionDefinitionKeys.actionDefinition({
                    actionName: operationName,
                    componentName: componentDefinition.name,
                    componentVersion: componentDefinition.version,
                }),
                {properties: []}
            );

            workflowDataStoreState.nodes = [{data: {}, id: 'placeholder-1'}];

            const user = userEvent.setup();

            renderOperationList(queryClient, componentDefinition);

            await user.click(screen.getByText(title));

            await waitFor(() => {
                expect(saveWorkflowDefinitionMock).toHaveBeenCalledTimes(1);
            });

            return saveWorkflowDefinitionMock.mock.calls[0][0].nodeData as Record<string, unknown>;
        }

        it('adds a plain Wait step without cluster elements', async () => {
            const nodeData = await addOperation(waitComponentDefinition, 'After Time Interval', 'afterTimeInterval');

            expect(nodeData).not.toHaveProperty('clusterElements');
        });

        it('adds Ask and Wait with cluster elements', async () => {
            const nodeData = await addOperation(waitComponentDefinition, 'Ask and Wait', 'askAndWait');

            expect(nodeData.clusterElements).toEqual({});
        });

        it('adds every operation of a cluster root that does not list its actions with cluster elements', async () => {
            const nodeData = await addOperation(
                {
                    ...waitComponentDefinition,
                    actionClusterElementTypes: undefined,
                } as unknown as ComponentDefinition,
                'After Time Interval',
                'afterTimeInterval'
            );

            expect(nodeData.clusterElements).toEqual({});
        });
    });
});
