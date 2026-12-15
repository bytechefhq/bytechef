import {act, renderHook} from '@testing-library/react';
import {type Node} from '@xyflow/react';
import {describe, expect, it} from 'vitest';

import useLayoutedGraph from '../useLayoutedGraph';

const layoutedNode = (id: string, x: number): Node => ({data: {}, id, position: {x, y: 0}});

describe('useLayoutedGraph', () => {
    it('carries the measured sizes over to the next layout', () => {
        const {result} = renderHook(() => useLayoutedGraph());

        act(() => result.current.applyLayout({edges: [], nodes: [layoutedNode('first', 0)]}));

        act(() =>
            result.current.handleNodesChange([{dimensions: {height: 50, width: 200}, id: 'first', type: 'dimensions'}])
        );

        act(() =>
            result.current.applyLayout({edges: [], nodes: [layoutedNode('first', 300), layoutedNode('new', 600)]})
        );

        const [firstNode, newNode] = result.current.graph.nodes;

        expect(firstNode.position.x).toBe(300);
        expect(firstNode.measured).toEqual({height: 50, width: 200});
        expect(newNode.measured).toBeUndefined();
    });
});
