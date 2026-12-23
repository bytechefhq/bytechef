import {beforeEach, describe, expect, test, vi} from 'vitest';

import useWorkflowEditorStore from '../stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '../stores/useWorkflowNodeDetailsPanelStore';
import {registerPropertySaveOverride} from './propertySaveOverrides';
import saveProperty from './saveProperty';

vi.mock('./workflowMutationQueue', () => ({
    enqueueWorkflowMutation: (execute: () => Promise<unknown>) => execute(),
}));

vi.mock('./encodingUtils', () => ({
    decodePath: (path: string) => path,
}));

function createMockMutation(
    mutateAsync = vi.fn().mockResolvedValue({displayConditions: {}, metadata: {}, parameters: {}})
) {
    return {
        context: undefined,
        data: undefined,
        error: null,
        failureCount: 0,
        failureReason: null,
        isError: false as const,
        isIdle: true as const,
        isPaused: false,
        isPending: false as const,
        isSuccess: false as const,
        mutate: vi.fn(),
        mutateAsync,
        reset: vi.fn(),
        status: 'idle' as const,
        submittedAt: 0,
        variables: undefined,
    };
}

describe('saveProperty', () => {
    beforeEach(() => {
        useWorkflowNodeDetailsPanelStore.setState({
            currentNode: undefined,
        });

        useWorkflowEditorStore.setState({
            rootClusterElementNodeData: undefined,
        });
    });

    test('uses currentNode.workflowNodeName when rootClusterElementNodeData is undefined for a regular node', async () => {
        const mutateAsync = vi.fn().mockResolvedValue({displayConditions: {}, metadata: {}, parameters: {}});

        useWorkflowNodeDetailsPanelStore.setState({
            currentNode: {componentName: 'test', workflowNodeName: 'test_1'} as never,
        });

        useWorkflowEditorStore.setState({
            rootClusterElementNodeData: undefined,
        });

        saveProperty({
            path: 'parameters.field',
            type: 'STRING',
            updateWorkflowNodeParameterMutation: createMockMutation(mutateAsync),
            workflowId: 'workflow-1',
        });

        await vi.waitFor(() => {
            expect(mutateAsync).toHaveBeenCalledTimes(1);
        });

        const callArgs = mutateAsync.mock.calls[0][0];

        expect(callArgs.workflowNodeName).toBe('test_1');
    });

    test('sends a plain task its own name even when a root is in the store', async () => {
        const mutateAsync = vi.fn().mockResolvedValue({displayConditions: {}, metadata: {}, parameters: {}});

        useWorkflowNodeDetailsPanelStore.setState({
            currentNode: {componentName: 'test', workflowNodeName: 'test_1'} as never,
        });

        useWorkflowEditorStore.setState({
            rootClusterElementNodeData: {componentName: 'root', workflowNodeName: 'root_1'} as never,
        });

        saveProperty({
            path: 'parameters.field',
            type: 'STRING',
            updateWorkflowNodeParameterMutation: createMockMutation(mutateAsync),
            workflowId: 'workflow-1',
        });

        await vi.waitFor(() => {
            expect(mutateAsync).toHaveBeenCalledTimes(1);
        });

        const callArgs = mutateAsync.mock.calls[0][0];

        expect(callArgs.workflowNodeName).toBe('test_1');
    });

    test('sends a cluster root its own name, resolved from the node', async () => {
        const mutateAsync = vi.fn().mockResolvedValue({displayConditions: {}, metadata: {}, parameters: {}});

        useWorkflowNodeDetailsPanelStore.setState({
            currentNode: {clusterRoot: true, componentName: 'aiAgent', workflowNodeName: 'aiAgent_1'} as never,
        });

        useWorkflowEditorStore.setState({
            rootClusterElementNodeData: {componentName: 'root', workflowNodeName: 'root_1'} as never,
        });

        saveProperty({
            path: 'parameters.field',
            type: 'STRING',
            updateWorkflowNodeParameterMutation: createMockMutation(mutateAsync),
            workflowId: 'workflow-1',
        });

        await vi.waitFor(() => {
            expect(mutateAsync).toHaveBeenCalledTimes(1);
        });

        expect(mutateAsync.mock.calls[0][0].workflowNodeName).toBe('aiAgent_1');
    });

    test('hands a path with a registered save override to it instead of the node parameter mutation', () => {
        const mutateAsync = vi.fn();
        const save = vi.fn();
        const successCallback = vi.fn();

        useWorkflowNodeDetailsPanelStore.setState({
            currentNode: {componentName: 'graph', workflowNodeName: 'graph_1'} as never,
        });

        const unregister = registerPropertySaveOverride({
            path: 'transitions[0].condition',
            save,
            workflowNodeName: 'graph_1',
        });

        saveProperty({
            path: 'transitions[0].condition',
            successCallback,
            type: 'STRING',
            updateWorkflowNodeParameterMutation: createMockMutation(mutateAsync),
            value: '=x',
            workflowId: 'workflow-1',
        });

        unregister();

        expect(save).toHaveBeenCalledWith('=x');
        expect(mutateAsync).not.toHaveBeenCalled();
        expect(successCallback).toHaveBeenCalledTimes(1);
    });

    test.each([
        {currentNode: {componentName: 'test', workflowNodeName: 'test_1'}, kind: 'node'},
        {
            currentNode: {clusterElementType: 'tools', componentName: 'test', workflowNodeName: 'test_1'},
            kind: 'cluster element',
        },
    ])('tells the caller when changing the parameter of a $kind failed', ({currentNode}) => {
        const consoleError = vi.spyOn(console, 'error').mockImplementation(() => {});
        const errorCallback = vi.fn();

        const mutation = createMockMutation(
            vi.fn((_request, {onError}) => {
                onError(new Error('refused'));

                return Promise.resolve();
            })
        );

        useWorkflowNodeDetailsPanelStore.setState({currentNode: currentNode as never});

        saveProperty({
            errorCallback,
            path: 'field',
            type: 'STRING',
            updateClusterElementParameterMutation: mutation,
            updateWorkflowNodeParameterMutation: mutation,
            value: 'value',
            workflowId: 'workflow-1',
        });

        expect(errorCallback).toHaveBeenCalledTimes(1);

        consoleError.mockRestore();
    });
});
