import {NodeDataType} from '@/shared/types';
import {beforeEach, describe, expect, it} from 'vitest';

import useWorkflowNodeDetailsPanelStore from '../../stores/useWorkflowNodeDetailsPanelStore';
import updateCurrentNodeFields from './updateCurrentNodeFields';

const setCurrentNode = (currentNode: Partial<NodeDataType> | undefined) =>
    useWorkflowNodeDetailsPanelStore.setState({currentNode: currentNode as NodeDataType | undefined});

const getCurrentNode = () => useWorkflowNodeDetailsPanelStore.getState().currentNode;

describe('updateCurrentNodeFields', () => {
    beforeEach(() => {
        setCurrentNode({
            componentName: 'ssh',
            parameters: {commands: ['ls -la', 'whoami']},
            workflowNodeName: 'ssh_1',
        });
    });

    // The panel's effects compute their fields from the node as it was when they rendered. In the same
    // commit useSyncCurrentNodeParameters may already have given the store newer parameters, so the
    // fields have to land on the node the store holds, not on the rendered copy.
    it('keeps parameters the store received after the caller rendered', () => {
        const renderedNode = getCurrentNode()!;

        setCurrentNode({...renderedNode, parameters: {commands: ['ls -la', 'whoami', 'uptime']}});

        updateCurrentNodeFields(renderedNode.workflowNodeName, {connectionId: 7});

        expect(getCurrentNode()).toMatchObject({
            connectionId: 7,
            parameters: {commands: ['ls -la', 'whoami', 'uptime']},
        });
    });

    it('leaves the store alone when another node was opened in the meantime', () => {
        setCurrentNode({componentName: 'var', parameters: {}, workflowNodeName: 'var_1'});

        const openNode = getCurrentNode();

        updateCurrentNodeFields('ssh_1', {connectionId: 7});

        expect(getCurrentNode()).toBe(openNode);
    });

    it('does nothing when no node is open', () => {
        setCurrentNode(undefined);

        updateCurrentNodeFields('ssh_1', {connectionId: 7});

        expect(getCurrentNode()).toBeUndefined();
    });
});
