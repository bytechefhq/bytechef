import {Connection, Edge, Node} from '@xyflow/react';
import {describe, expect, it} from 'vitest';

import {findSelectedAgentTransition, resolveAgentConnection} from '../agentTransitions';
import createAgentFlowEdges from '../createAgentFlowEdges';

const node = (id: string, agentGraphName?: string): Node => ({
    data: {agentGraphName, topLevelClusterRootId: 'springAgent_1'},
    id,
    position: {x: 0, y: 0},
});

const nodes = [node('writer', 'review'), node('critic', 'review'), node('other', 'otherGraph'), node('triage')];

const connect = (source: string, target: string): Connection => ({
    source,
    sourceHandle: `${source}-agent-transition-source`,
    target,
    targetHandle: `${target}-agent-transition-target`,
});

describe('resolveAgentConnection', () => {
    it('connects two agents of the same graph', () => {
        expect(resolveAgentConnection(connect('writer', 'critic'), nodes)).toEqual({
            clusterRootId: 'springAgent_1',
            from: 'writer',
            graphName: 'review',
            to: 'critic',
        });
    });

    it('refuses other graphs, agents outside a graph, the agent itself and other handles', () => {
        expect(resolveAgentConnection(connect('writer', 'other'), nodes)).toBeUndefined();
        expect(resolveAgentConnection(connect('writer', 'triage'), nodes)).toBeUndefined();
        expect(resolveAgentConnection(connect('triage', 'writer'), nodes)).toBeUndefined();
        expect(resolveAgentConnection(connect('writer', 'writer'), nodes)).toBeUndefined();
        expect(
            resolveAgentConnection({...connect('writer', 'critic'), targetHandle: 'critic-other'}, nodes)
        ).toBeUndefined();
    });
});

describe('transitions of the drawn lines', () => {
    const createEdges = (transitions: unknown[]): Edge[] =>
        createAgentFlowEdges({
            clusterElements: {
                agents: [
                    {
                        clusterElements: {
                            agents: [
                                {name: 'writer', type: 'springAgent/v1/agent'},
                                {name: 'critic', type: 'springAgent/v1/agent'},
                            ],
                        },
                        name: 'review',
                        parameters: {transitions},
                        type: 'springAgent/v1/graph',
                    },
                ],
            },
            groupName: 'springAgent_1',
            type: 'springAgent/v1/run',
        });

    const back = {from: 'critic', to: 'writer'};

    it('keeps the position in the list when an entry before it is not drawn', () => {
        const [edge] = createEdges([null, {from: 'writer', to: 'missing'}, back]);

        expect(findSelectedAgentTransition([edge])).toBeUndefined();
        expect(findSelectedAgentTransition([{...edge, selected: true}])).toEqual({
            clusterRootId: 'springAgent_1',
            graphName: 'review',
            index: 2,
            transition: back,
        });
    });

    it('keeps the id of a line when a transition before it is deleted', () => {
        const [, edge] = createEdges([{from: 'writer', to: 'critic'}, back]);

        expect(createEdges([back])[0].id).toBe(edge.id);
    });
});
