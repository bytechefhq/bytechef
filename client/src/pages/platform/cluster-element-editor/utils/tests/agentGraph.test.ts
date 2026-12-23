import {ClusterElementItemType, ClusterElementsType, GraphTransitionType} from '@/shared/types';
import {describe, expect, it} from 'vitest';

import findAndRemoveClusterElement from '../../../workflow-editor/utils/findAndRemoveClusterElement';
import {updateGraphTransitions} from '../agentGraph';

const agent = (name: string): ClusterElementItemType => ({name, type: 'springAgent/v1/agent'});

const review: ClusterElementItemType = {
    clusterElements: {agents: [agent('writer'), agent('critic'), agent('translate')]},
    name: 'review',
    parameters: {
        startNode: 'writer',
        transitions: [
            {from: 'writer', to: 'critic'},
            {from: 'critic', to: 'translate'},
        ],
    },
    type: 'springAgent/v1/graph',
};

const clusterElements: ClusterElementsType = {
    agents: [
        agent('triage'),
        {clusterElements: {agents: [review]}, name: 'steps', type: 'springAgent/v1/sequence'} as ClusterElementItemType,
    ],
    model: {name: 'model_1', type: 'ollama/v1/model'} as ClusterElementItemType,
};

const getReview = (elements: ClusterElementsType) => {
    const [, steps] = elements.agents as ClusterElementItemType[];

    return (steps.clusterElements!.agents as ClusterElementItemType[])[0];
};

describe('updateGraphTransitions', () => {
    it('changes the transitions of a graph inside another group and keeps everything else', () => {
        const added: GraphTransitionType = {from: 'critic', to: 'writer'};

        const updatedElements = updateGraphTransitions(clusterElements, 'review', (transitions) => [
            ...transitions,
            added,
        ]);

        expect(getReview(updatedElements).parameters).toEqual({
            startNode: 'writer',
            transitions: [...review.parameters!.transitions, added],
        });
        expect(updatedElements.model).toBe(clusterElements.model);
        expect(getReview(clusterElements)).toEqual(review);
    });

    it('returns the same object when nothing changes', () => {
        expect(updateGraphTransitions(clusterElements, 'review', (transitions) => transitions)).toBe(clusterElements);
        expect(updateGraphTransitions(clusterElements, 'missing', () => [])).toBe(clusterElements);
    });
});

describe('findAndRemoveClusterElement', () => {
    it('removes the transitions and the start of a deleted agent', () => {
        const {elements} = findAndRemoveClusterElement({clickedElementName: 'writer', clusterElements});

        expect(getReview(elements).parameters).toEqual({transitions: [{from: 'critic', to: 'translate'}]});
    });

    it('removes the branches of a deleted agent', () => {
        const route: ClusterElementItemType = {
            clusterElements: {agents: [agent('billing'), agent('technical')]},
            name: 'route',
            parameters: {branches: [{condition: '=true', to: 'billing'}, {to: 'technical'}]},
            type: 'springAgent/v1/conditional',
        };

        const {elements} = findAndRemoveClusterElement({
            clickedElementName: 'billing',
            clusterElements: {agents: [route]},
        });

        expect((elements.agents as ClusterElementItemType[])[0].parameters).toEqual({branches: [{to: 'technical'}]});
    });
});
