import {NodeDataType} from '@/shared/types';
import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

import useWorkflowDataStore from '../../stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from '../../stores/useWorkflowNodeDetailsPanelStore';
import useSyncCurrentNodeParameters from './useSyncCurrentNodeParameters';

const setDefinition = (definition: object) =>
    useWorkflowDataStore.setState({
        workflow: {definition: JSON.stringify(definition), id: 'workflow-1', nodeNames: []},
    });

const setCurrentNode = (currentNode: Partial<NodeDataType>) =>
    useWorkflowNodeDetailsPanelStore.setState({currentNode: currentNode as NodeDataType});

const getCurrentNode = () => useWorkflowNodeDetailsPanelStore.getState().currentNode;

const createSetTask = (value: object, metadata?: object) => ({
    metadata,
    name: 'set_1',
    parameters: {type: 'OBJECT', value},
    type: 'var/v1/set',
});

describe('useSyncCurrentNodeParameters', () => {
    beforeEach(() => {
        setDefinition({tasks: [createSetTask({longName: 'example'})]});

        setCurrentNode({
            label: 'Set Object Variable',
            parameters: {type: 'OBJECT', value: {longName: 'example'}},
            type: 'var/v1/set',
            workflowNodeName: 'set_1',
        });
    });

    it('takes over the parameters of the open node when the workflow changes outside the panel', () => {
        renderHook(() => useSyncCurrentNodeParameters());

        act(() => setDefinition({tasks: [createSetTask({value: 'example'}, {ui: {dynamicPropertyTypes: {}}})]}));

        expect(getCurrentNode()).toMatchObject({
            label: 'Set Object Variable',
            metadata: {ui: {dynamicPropertyTypes: {}}},
            parameters: {type: 'OBJECT', value: {value: 'example'}},
        });
    });

    it('keeps the parameters object when only the position of the node changes', () => {
        const parameters = getCurrentNode()?.parameters;

        renderHook(() => useSyncCurrentNodeParameters());

        act(() => setDefinition({tasks: [createSetTask({longName: 'example'}, {ui: {nodePosition: {x: 1, y: 2}}})]}));

        expect(getCurrentNode()?.metadata).toEqual({ui: {nodePosition: {x: 1, y: 2}}});
        expect(getCurrentNode()?.parameters).toBe(parameters);
    });

    it('leaves the node alone when nothing about it changed', () => {
        const currentNode = getCurrentNode();

        renderHook(() => useSyncCurrentNodeParameters());

        act(() =>
            setDefinition({
                tasks: [createSetTask({longName: 'example'}), {name: 'info_1', type: 'logger/v1/info'}],
            })
        );

        expect(getCurrentNode()).toBe(currentNode);
    });

    it('waits while the operation of the node is being changed', () => {
        renderHook(() => useSyncCurrentNodeParameters());

        act(() => setDefinition({tasks: [{...createSetTask({value: 'example'}), type: 'var/v1/get'}]}));

        expect(getCurrentNode()?.parameters).toEqual({type: 'OBJECT', value: {longName: 'example'}});

        act(() => setCurrentNode({...getCurrentNode(), type: 'var/v1/get'}));

        expect(getCurrentNode()?.parameters).toEqual({type: 'OBJECT', value: {value: 'example'}});
    });

    it('keeps the open node when it is no longer in the workflow', () => {
        const currentNode = getCurrentNode();

        renderHook(() => useSyncCurrentNodeParameters());

        act(() => setDefinition({tasks: []}));

        expect(getCurrentNode()).toBe(currentNode);
    });

    it('finds triggers and tasks nested in a task dispatcher', () => {
        renderHook(() => useSyncCurrentNodeParameters());

        act(() =>
            setDefinition({
                tasks: [
                    {
                        name: 'condition_1',
                        parameters: {caseTrue: [createSetTask({nested: 'example'})]},
                        type: 'condition/v1',
                    },
                ],
                triggers: [{name: 'trigger_1', parameters: {cron: '0 9 * * *'}, type: 'schedule/v1/cron'}],
            })
        );

        expect(getCurrentNode()?.parameters).toEqual({type: 'OBJECT', value: {nested: 'example'}});

        act(() => setCurrentNode({parameters: {cron: 'old'}, type: 'schedule/v1/cron', workflowNodeName: 'trigger_1'}));

        expect(getCurrentNode()?.parameters).toEqual({cron: '0 9 * * *'});
    });

    it('finds a cluster element of the root task', () => {
        setCurrentNode({
            clusterElementType: 'model',
            parameters: {model: 'old'},
            type: 'openAi/v1/model',
            workflowNodeName: 'openAi_1',
        });

        setDefinition({
            tasks: [
                {
                    clusterElements: {
                        model: {name: 'openAi_1', parameters: {model: 'new'}, type: 'openAi/v1/model'},
                    },
                    name: 'aiAgent_1',
                    type: 'aiAgent/v1/chat',
                },
            ],
        });

        renderHook(() => useSyncCurrentNodeParameters('aiAgent_1'));

        expect(getCurrentNode()?.parameters).toEqual({model: 'new'});
    });
});
