import {Workflow, WorkflowTrigger} from '@/shared/middleware/platform/configuration';
import {NodeDataType} from '@/shared/types';
import {QueryClient} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useWorkflowDataStore from '../../stores/useWorkflowDataStore';
import useWorkflowEditorStore from '../../stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '../../stores/useWorkflowNodeDetailsPanelStore';
import handleDeleteTask from '../handleDeleteTask';
import handleDeleteTrigger from '../handleDeleteTrigger';
import {
    NodeActionDependenciesI,
    copyNodeToClipboard,
    deleteWorkflowNode,
    getNodeActionAvailability,
    getWorkflowNodeData,
    pasteNodeAfter,
    requestNodeDelete,
} from '../nodeActions';
import pasteNode from '../pasteNode';

vi.mock('../handleDeleteTask', () => ({default: vi.fn()}));
vi.mock('../handleDeleteTrigger', () => ({default: vi.fn()}));
vi.mock('../pasteNode', () => ({default: vi.fn()}));

const TASK_DATA: NodeDataType = {
    componentName: 'slack',
    label: 'Slack',
    name: 'slack_1',
    workflowNodeName: 'slack_1',
};

const TRIGGER_DATA: NodeDataType = {
    componentName: 'webhook',
    label: 'Webhook',
    name: 'trigger_1',
    trigger: true,
    workflowNodeName: 'trigger_1',
};

const MANUAL_TRIGGER_DATA: NodeDataType = {
    componentName: 'manual',
    label: 'Manual',
    name: 'trigger_1',
    trigger: true,
    workflowNodeName: 'trigger_1',
};

const CLUSTER_ELEMENT_DATA: NodeDataType = {
    clusterElementType: 'tools',
    componentName: 'httpClient',
    name: 'httpClient_1',
    workflowNodeName: 'httpClient_1',
};

const WEBHOOK_TRIGGER: WorkflowTrigger = {name: 'trigger_1', type: 'webhook/v1/webhook'};
const SCHEDULE_TRIGGER: WorkflowTrigger = {name: 'trigger_2', type: 'schedule/v1/schedule'};

const dependencies: NodeActionDependenciesI = {
    cancelWorkflowQueries: vi.fn(),
    invalidateWorkflowQueries: vi.fn(),
    queryClient: new QueryClient(),
    updateWorkflowMutation: {mutate: vi.fn()} as unknown as NodeActionDependenciesI['updateWorkflowMutation'],
};

function makeWorkflow(triggers: WorkflowTrigger[] = []): Workflow {
    return {id: 'workflow-1', triggers};
}

describe('getNodeActionAvailability', () => {
    it('offers everything but paste on a task while nothing is copied', () => {
        expect(getNodeActionAvailability(TASK_DATA, makeWorkflow(), undefined, undefined)).toEqual({
            copy: true,
            cut: true,
            delete: true,
            disable: true,
            paste: false,
        });
    });

    it('offers paste on a task once a node of this workflow is copied', () => {
        expect(getNodeActionAvailability(TASK_DATA, makeWorkflow(), 'workflow-1', TASK_DATA).paste).toBe(true);
    });

    it('offers no paste on a task while the copied node belongs to another workflow', () => {
        expect(getNodeActionAvailability(TASK_DATA, makeWorkflow(), 'workflow-2', TASK_DATA).paste).toBe(false);
    });

    it('offers no paste when neither the workflow nor the clipboard carries an id and nothing is copied', () => {
        expect(getNodeActionAvailability(TASK_DATA, {}, undefined, undefined).paste).toBe(false);
    });

    it.each([
        ['cluster element', CLUSTER_ELEMENT_DATA],
        ['nested cluster root', {...CLUSTER_ELEMENT_DATA, isNestedClusterRoot: true}],
    ])('offers only delete on a %s, even with a node copied', (_nodeKind, nodeData) => {
        expect(getNodeActionAvailability(nodeData, makeWorkflow(), 'workflow-1', TASK_DATA)).toEqual({
            copy: false,
            cut: false,
            delete: true,
            disable: false,
            paste: false,
        });
    });

    it('offers everything on a main cluster root', () => {
        const aiAgentData: NodeDataType = {
            clusterRoot: true,
            componentName: 'aiAgent',
            name: 'aiAgent_1',
            workflowNodeName: 'aiAgent_1',
        };

        expect(getNodeActionAvailability(aiAgentData, makeWorkflow(), 'workflow-1', TASK_DATA)).toEqual({
            copy: true,
            cut: true,
            delete: true,
            disable: true,
            paste: true,
        });
    });

    it('offers only delete and disable on a trigger next to another enabled one, even with a node copied', () => {
        const workflow = makeWorkflow([WEBHOOK_TRIGGER, SCHEDULE_TRIGGER]);

        expect(getNodeActionAvailability(TRIGGER_DATA, workflow, 'workflow-1', TASK_DATA)).toEqual({
            copy: false,
            cut: false,
            delete: true,
            disable: true,
            paste: false,
        });
    });

    it('offers neither delete nor disable on the last enabled trigger', () => {
        const workflow = makeWorkflow([WEBHOOK_TRIGGER, {...SCHEDULE_TRIGGER, disabled: true}]);

        expect(getNodeActionAvailability(TRIGGER_DATA, workflow, undefined, undefined)).toMatchObject({
            delete: false,
            disable: false,
        });
    });

    it('offers no delete on the only trigger, even when it is disabled', () => {
        const workflow = makeWorkflow([{...WEBHOOK_TRIGGER, disabled: true}]);

        expect(
            getNodeActionAvailability({...TRIGGER_DATA, disabled: true}, workflow, undefined, undefined)
        ).toMatchObject({delete: false, disable: true});
    });

    it('offers delete and disable on a disabled trigger next to an enabled one', () => {
        const workflow = makeWorkflow([{...WEBHOOK_TRIGGER, disabled: true}, SCHEDULE_TRIGGER]);

        expect(
            getNodeActionAvailability({...TRIGGER_DATA, disabled: true}, workflow, undefined, undefined)
        ).toMatchObject({delete: true, disable: true});
    });

    it('offers no disable on a manual trigger but lets it be deleted next to an enabled trigger', () => {
        const workflow = makeWorkflow([{name: 'trigger_1', type: 'manual/v1/manual'}, SCHEDULE_TRIGGER]);

        expect(getNodeActionAvailability(MANUAL_TRIGGER_DATA, workflow, undefined, undefined)).toMatchObject({
            delete: true,
            disable: false,
        });
    });

    it('keeps a manual trigger marked disabled as the last enabled trigger', () => {
        const workflow = makeWorkflow([
            {disabled: true, name: 'trigger_1', type: 'manual/v1/manual'},
            {...SCHEDULE_TRIGGER, disabled: true},
        ]);

        expect(
            getNodeActionAvailability({...MANUAL_TRIGGER_DATA, disabled: true}, workflow, undefined, undefined)
        ).toMatchObject({delete: false, disable: false});
    });
});

describe('getWorkflowNodeData', () => {
    beforeEach(() => {
        useWorkflowDataStore.setState({nodes: [{data: TASK_DATA, id: 'slack_1', position: {x: 0, y: 0}}]});
    });

    it('returns the data of the canvas node with that name', () => {
        expect(getWorkflowNodeData('slack_1')).toBe(TASK_DATA);
    });

    it('returns undefined for a name that is not on the canvas', () => {
        expect(getWorkflowNodeData('slack_2')).toBeUndefined();
    });
});

describe('copyNodeToClipboard', () => {
    beforeEach(() => {
        useWorkflowEditorStore.setState({copiedNode: undefined, copiedWorkflowId: undefined});
    });

    it('stores the node with the given label and the workflow it came from', () => {
        copyNodeToClipboard(TASK_DATA, 'Notify team', 'workflow-1');

        expect(useWorkflowEditorStore.getState().copiedNode).toEqual({...TASK_DATA, label: 'Notify team'});
        expect(useWorkflowEditorStore.getState().copiedWorkflowId).toBe('workflow-1');
    });

    it('leaves the copy unlabelled when the node has no label', () => {
        copyNodeToClipboard({...TASK_DATA, label: undefined}, undefined, 'workflow-1');

        expect(useWorkflowEditorStore.getState().copiedNode?.label).toBeUndefined();
    });
});

describe('pasteNodeAfter', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    it('pastes after a nested task inside the same dispatcher branch', () => {
        pasteNodeAfter({...TASK_DATA, loopData: {index: 2, loopId: 'loop_1'}}, dependencies);

        expect(pasteNode).toHaveBeenCalledExactlyOnceWith({
            cancelWorkflowQueries: dependencies.cancelWorkflowQueries,
            sourceNodeName: 'slack_1',
            taskDispatcherContext: {index: 3, loopId: 'loop_1', taskDispatcherId: 'loop_1'},
            updateWorkflowMutation: dependencies.updateWorkflowMutation,
        });
    });

    it('pastes after the each of a task even when the each is not on the canvas', () => {
        useWorkflowDataStore.setState({nodes: []});

        pasteNodeAfter({...TASK_DATA, eachData: {eachId: 'each_1', index: 0}}, dependencies);

        expect(pasteNode).toHaveBeenCalledExactlyOnceWith({
            cancelWorkflowQueries: dependencies.cancelWorkflowQueries,
            sourceNodeName: 'each_1',
            taskDispatcherContext: undefined,
            updateWorkflowMutation: dependencies.updateWorkflowMutation,
        });
    });

    it('passes no dispatcher context when pasting after a task dispatcher', () => {
        const loopData: NodeDataType = {
            componentName: 'loop',
            name: 'loop_1',
            taskDispatcher: true,
            taskDispatcherId: 'loop_1',
            workflowNodeName: 'loop_1',
        };

        pasteNodeAfter(loopData, dependencies);

        expect(pasteNode).toHaveBeenCalledExactlyOnceWith({
            cancelWorkflowQueries: dependencies.cancelWorkflowQueries,
            sourceNodeName: 'loop_1',
            taskDispatcherContext: undefined,
            updateWorkflowMutation: dependencies.updateWorkflowMutation,
        });
    });
});

describe('deleteWorkflowNode', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        useWorkflowDataStore.setState({workflow: {id: 'workflow-1', nodeNames: []}});
        useWorkflowEditorStore.setState({rootClusterElementNodeData: undefined});
        useWorkflowNodeDetailsPanelStore.setState({currentNode: undefined});
    });

    it('deletes a trigger through handleDeleteTrigger only', () => {
        deleteWorkflowNode(TRIGGER_DATA, dependencies);

        expect(handleDeleteTrigger).toHaveBeenCalledExactlyOnceWith({
            cancelWorkflowQueries: dependencies.cancelWorkflowQueries,
            invalidateWorkflowQueries: dependencies.invalidateWorkflowQueries,
            triggerName: 'trigger_1',
            updateWorkflowMutation: dependencies.updateWorkflowMutation,
            workflow: useWorkflowDataStore.getState().workflow,
        });
        expect(handleDeleteTask).not.toHaveBeenCalled();
    });

    it('deletes a task through handleDeleteTask only, with the store values of the moment', () => {
        const currentNode: NodeDataType = {...TASK_DATA, label: 'Open in the panel'};
        const rootClusterElementNodeData: NodeDataType = {
            clusterRoot: true,
            componentName: 'aiAgent',
            name: 'aiAgent_1',
            workflowNodeName: 'aiAgent_1',
        };
        const workflow = {id: 'workflow-1', nodeNames: [], version: 7};

        useWorkflowDataStore.setState({workflow});
        useWorkflowEditorStore.setState({rootClusterElementNodeData});
        useWorkflowNodeDetailsPanelStore.setState({currentNode});

        deleteWorkflowNode(TASK_DATA, dependencies);

        expect(handleDeleteTask).toHaveBeenCalledExactlyOnceWith({
            cancelWorkflowQueries: dependencies.cancelWorkflowQueries,
            currentNode,
            data: TASK_DATA,
            invalidateWorkflowQueries: dependencies.invalidateWorkflowQueries,
            queryClient: dependencies.queryClient,
            rootClusterElementNodeData,
            setCurrentNode: useWorkflowNodeDetailsPanelStore.getState().setCurrentNode,
            setRootClusterElementNodeData: useWorkflowEditorStore.getState().setRootClusterElementNodeData,
            updateWorkflowMutation: dependencies.updateWorkflowMutation,
            workflow,
        });
        expect(handleDeleteTrigger).not.toHaveBeenCalled();
    });
});

describe('requestNodeDelete', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        useWorkflowEditorStore.setState({pendingNodeDelete: undefined});
    });

    it('asks for the confirmation and deletes nothing itself', () => {
        requestNodeDelete(CLUSTER_ELEMENT_DATA, 'Fetch order');

        expect(useWorkflowEditorStore.getState().pendingNodeDelete).toEqual({
            label: 'Fetch order',
            nodeData: CLUSTER_ELEMENT_DATA,
        });
        expect(handleDeleteTask).not.toHaveBeenCalled();
        expect(handleDeleteTrigger).not.toHaveBeenCalled();
    });
});
