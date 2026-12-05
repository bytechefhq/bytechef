import {FINAL_PLACEHOLDER_NODE_ID, NODE_WIDTH, TRIGGER_PLACEHOLDER_NODE_ID} from '@/shared/constants';
import {Node} from '@xyflow/react';
import {describe, expect, it} from 'vitest';

import {buildTriggerFanInEdges, getLayoutNodeSize, getTriggerRowLayoutWidth} from '../layoutUtils';

const triggerNode = (id: string): Node => ({data: {trigger: true}, id, position: {x: 0, y: 0}, type: 'workflow'});

const labelledTriggerNode = (id: string, label: string): Node => ({
    data: {label, operationName: 'newRecord', trigger: true, workflowNodeName: id},
    id,
    position: {x: 0, y: 0},
    type: 'workflow',
});

describe('buildTriggerFanInEdges', () => {
    it('connects a single trigger with a plain workflow edge', () => {
        const edges = buildTriggerFanInEdges([triggerNode('trigger_1')], 'task_1');

        expect(edges).toEqual([
            expect.objectContaining({
                data: undefined,
                id: 'trigger_1=>task_1',
                source: 'trigger_1',
                target: 'task_1',
                type: 'workflow',
            }),
        ]);
    });

    it('fans every trigger into the first task with the add button only on the middle edge', () => {
        const edges = buildTriggerFanInEdges(
            [triggerNode('trigger_1'), triggerNode('trigger_2'), triggerNode('trigger_3')],
            'task_1'
        );

        expect(edges.map((edge) => edge.type)).toEqual(['smoothstep', 'workflow', 'smoothstep']);
        expect(edges.every((edge) => edge.target === 'task_1')).toBe(true);
        expect(edges.every((edge) => (edge.data as {triggerFanIn?: boolean})?.triggerFanIn === true)).toBe(true);
    });

    it('draws every trigger edge as a placeholder edge when the triggers feed the final placeholder', () => {
        const edges = buildTriggerFanInEdges(
            [triggerNode('trigger_1'), triggerNode('trigger_2'), triggerNode('trigger_3')],
            FINAL_PLACEHOLDER_NODE_ID
        );

        expect(edges.map((edge) => edge.type)).toEqual(['placeholder', 'placeholder', 'placeholder']);
        expect(edges.every((edge) => (edge.data as {triggerFanIn?: boolean})?.triggerFanIn === true)).toBe(true);
    });

    it('keeps a single trigger feeding the final placeholder as a plain placeholder edge', () => {
        const [edge] = buildTriggerFanInEdges([triggerNode('trigger_1')], FINAL_PLACEHOLDER_NODE_ID);

        expect(edge.type).toBe('placeholder');
        expect(edge.data).toBeUndefined();
    });
});

describe('getLayoutNodeSize for triggers', () => {
    it('reserves a narrower cross-axis footprint for a trigger than for a task in TB', () => {
        expect(getLayoutNodeSize(triggerNode('trigger_1'), 'TB').width).toBeLessThan(NODE_WIDTH);
    });

    it('reserves a narrower cross-axis footprint for a trigger than for a task in LR', () => {
        expect(getLayoutNodeSize(triggerNode('trigger_1'), 'LR').height).toBeLessThan(NODE_WIDTH);
    });

    it('uses the shared trigger row width in TB only', () => {
        expect(getLayoutNodeSize(triggerNode('trigger_1'), 'TB', 300).width).toBe(300);
        expect(getLayoutNodeSize(triggerNode('trigger_1'), 'LR', 300).height).toBe(
            getLayoutNodeSize(triggerNode('trigger_1'), 'LR').height
        );
    });

    it('does not treat the add-trigger slot as a trigger', () => {
        const slot: Node = {data: {trigger: true}, id: TRIGGER_PLACEHOLDER_NODE_ID, position: {x: 0, y: 0}};

        expect(getLayoutNodeSize(slot, 'TB').width).toBe(NODE_WIDTH);
    });
});

describe('getTriggerRowLayoutWidth', () => {
    it('keeps the default width when every label is short', () => {
        expect(getTriggerRowLayoutWidth([triggerNode('trigger_1'), triggerNode('trigger_2')])).toBe(
            getLayoutNodeSize(triggerNode('trigger_1'), 'TB').width
        );
    });

    it('sizes the whole row by its longest label', () => {
        const shortTrigger = labelledTriggerNode('trigger_1', 'Manual');
        const longTrigger = labelledTriggerNode('trigger_2', 'A trigger with a much longer label');

        expect(getTriggerRowLayoutWidth([shortTrigger, longTrigger])).toBe(
            getTriggerRowLayoutWidth([longTrigger, shortTrigger])
        );
        expect(getTriggerRowLayoutWidth([shortTrigger, longTrigger])).toBeGreaterThan(
            getTriggerRowLayoutWidth([shortTrigger])
        );
    });
});
