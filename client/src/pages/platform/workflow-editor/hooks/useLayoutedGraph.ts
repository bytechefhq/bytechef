import {type Edge, type Node, type NodeChange, applyNodeChanges} from '@xyflow/react';
import {useCallback, useState} from 'react';

interface LayoutedGraphI {
    edges: Edge[];
    nodes: Node[];
}

function keepMeasuredSizes(nodes: Node[], measuredNodes: Node[]): Node[] {
    const measuredSizes = new Map(measuredNodes.map((node) => [node.id, node.measured]));

    return nodes.map((node) => ({...node, measured: node.measured ?? measuredSizes.get(node.id)}));
}

export default function useLayoutedGraph() {
    const [graph, setGraph] = useState<LayoutedGraphI>({edges: [], nodes: []});

    const applyLayout = useCallback(({edges, nodes}: LayoutedGraphI) => {
        setGraph((currentGraph) => ({edges, nodes: keepMeasuredSizes(nodes, currentGraph.nodes)}));
    }, []);

    const handleNodesChange = useCallback((nodeChanges: NodeChange[]) => {
        setGraph((currentGraph) => ({...currentGraph, nodes: applyNodeChanges(nodeChanges, currentGraph.nodes)}));
    }, []);

    return {applyLayout, graph, handleNodesChange};
}
