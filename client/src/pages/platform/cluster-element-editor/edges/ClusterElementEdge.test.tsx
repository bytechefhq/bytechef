import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import {GRAPH_TRANSITION_EDGE_COLOR} from '@/shared/constants';
import {render, screen} from '@testing-library/react';
import {EdgeProps, Node, Position} from '@xyflow/react';
import {CSSProperties} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useClusterElementsDataStore from '../stores/useClusterElementsDataStore';
import ClusterElementEdge from './ClusterElementEdge';

const {testNodeStatesState} = vi.hoisted(() => ({
    testNodeStatesState: {
        value: {} as Record<
            string,
            {status: 'RUNNING' | 'COMPLETED' | 'FAILED' | 'BLOCKED' | 'DENIED' | 'REDACTED' | 'WITHHELD'}
        >,
    },
}));

vi.mock('@/pages/platform/workflow-editor/hooks/useWorkflowTestNodeStates', () => ({
    default: () => testNodeStatesState.value,
}));

vi.mock('@xyflow/react', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@xyflow/react')>()),
    BaseEdge: ({className, style}: {className?: string; style?: CSSProperties}) => (
        <svg>
            <path className={className} data-testid="cluster-element-edge" style={style} />
        </svg>
    ),
}));

const TOOL_NODE: Node = {
    data: {workflowNodeName: 'httpClient_1'},
    id: 'httpClient_1',
    position: {x: 0, y: 0},
    type: 'workflow',
};

function renderEdge(stroke = '#d1d5db') {
    return render(
        <ClusterElementEdge
            {...({
                id: 'aiAgent_1=>aiAgent_1-httpClient_1',
                source: 'aiAgent_1',
                sourcePosition: Position.Bottom,
                sourceX: 0,
                sourceY: 0,
                style: {fill: 'none', stroke, strokeWidth: 2},
                target: 'httpClient_1',
                targetPosition: Position.Top,
                targetX: 0,
                targetY: 100,
            } as EdgeProps)}
        />
    );
}

describe('ClusterElementEdge', () => {
    beforeEach(() => {
        useClusterElementsDataStore.setState({nodes: []});
        useWorkflowDataStore.setState({nodes: [TOOL_NODE]});

        testNodeStatesState.value = {};
    });

    it('colours the wire of a called element by its outcome and drops the inline grey stroke', () => {
        testNodeStatesState.value = {httpClient_1: {status: 'FAILED'}};

        renderEdge();

        const edge = screen.getByTestId('cluster-element-edge');

        expect(edge).toHaveClass('stroke-red-500');
        expect(edge.style.stroke).toBe('');
    });

    it.each([
        ['BLOCKED', 'stroke-amber-500'],
        ['DENIED', 'stroke-rose-500'],
        ['REDACTED', 'stroke-sky-500'],
        ['WITHHELD', 'stroke-amber-500'],
    ] as const)('colours the wire of a %s element %s', (status, className) => {
        testNodeStatesState.value = {httpClient_1: {status}};

        renderEdge();

        expect(screen.getByTestId('cluster-element-edge')).toHaveClass(className);
    });

    it('keeps the color of a direction line during a run', () => {
        testNodeStatesState.value = {httpClient_1: {status: 'COMPLETED'}};

        renderEdge(GRAPH_TRANSITION_EDGE_COLOR);

        const edge = screen.getByTestId('cluster-element-edge');

        expect(edge).not.toHaveClass('stroke-green-500');
        expect(edge.style.stroke).not.toBe('');
    });

    it('keeps the grey wire of an element that was not called', () => {
        renderEdge();

        const edge = screen.getByTestId('cluster-element-edge');

        expect(edge).not.toHaveClass('stroke-green-500');
        expect(edge).not.toHaveClass('stroke-red-500');
        expect(edge.style.stroke).not.toBe('');
    });
});
