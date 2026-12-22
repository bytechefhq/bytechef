import {ClusterElementItemType, ClusterElementsType} from '@/shared/types';
import {describe, expect, it} from 'vitest';

import createAgentFlowEdges, {AgentFlowEdgeDataI} from '../createAgentFlowEdges';

const agent = (name: string): ClusterElementItemType => ({name, type: 'springAgent/v1/agent'});

const group = (
    name: string,
    groupType: string,
    members: ClusterElementItemType[],
    parameters: ClusterElementItemType['parameters'] = {}
): ClusterElementItemType => ({
    clusterElements: {agents: members},
    name,
    parameters,
    type: `springAgent/v1/${groupType}`,
});

const describeEdges = (clusterElements: ClusterElementsType, type = 'springAgent/v1/run') =>
    createAgentFlowEdges({clusterElements, groupName: 'springAgent_1', type}).map(({data, source, target}) => {
        const {label, labelOnly} = data as unknown as AgentFlowEdgeDataI;

        return `${source}>${target}${label ? `: ${label}` : ''}${labelOnly ? ' (label)' : ''}`;
    });

describe('createAgentFlowEdges', () => {
    it('connects the agents of the container and of a sequence in their order', () => {
        const agents = [
            agent('triage'),
            group('steps', 'sequence', [agent('writer'), agent('editor')]),
            agent('reply'),
        ];

        expect(describeEdges({agents})).toEqual(['triage>steps', 'steps>reply', 'writer>editor']);
    });

    it('labels the branches of a conditional', () => {
        const branches = [
            {condition: "=triage.category == 'billing'", to: 'billing'},
            {to: 'other'},
            {condition: '=true', to: 'missing'},
        ];

        expect(
            describeEdges({agents: [group('route', 'conditional', [agent('billing'), agent('other')], {branches})]})
        ).toEqual(["route>billing: triage.category == 'billing' (label)", 'route>other: otherwise (label)']);
    });

    it('leads back from the last to the first agent of a loop', () => {
        const members = [agent('writer'), agent('critic')];

        expect(describeEdges({agents: [group('refine', 'loop', members, {until: '=critic.approved'})]})).toEqual([
            'writer>critic',
            'critic>writer: until critic.approved',
        ]);

        expect(describeEdges({agents: [group('refine', 'loop', [agent('writer')])]})).toEqual([
            'writer>writer: repeat',
        ]);
    });

    it('uses the transitions of a graph and skips unknown agents', () => {
        const transitions = [
            {from: 'writer', to: 'critic'},
            {condition: '=!critic.approved', from: 'critic', to: 'writer'},
            {from: 'critic', to: 'missing'},
            null,
        ];

        expect(
            describeEdges({agents: [group('graph', 'graph', [agent('writer'), agent('critic')], {transitions})]})
        ).toEqual(['writer>critic', 'critic>writer: !critic.approved']);
    });

    it('has no order inside a parallel group', () => {
        expect(describeEdges({agents: [group('all', 'parallel', [agent('first'), agent('second')])]})).toEqual([]);
    });

    it('ignores parameters that are not lists yet', () => {
        expect(
            describeEdges({agents: [group('graph', 'graph', [agent('writer')], {transitions: '=other.transitions'})]})
        ).toEqual([]);
    });

    it('leaves other components alone', () => {
        expect(describeEdges({agents: [agent('first'), agent('second')]}, 'aiAgent/v1/chat')).toEqual([]);
    });
});
