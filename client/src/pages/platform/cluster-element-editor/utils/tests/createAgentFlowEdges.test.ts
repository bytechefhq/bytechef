import {ClusterElementItemType, ClusterElementsType} from '@/shared/types';
import {describe, expect, it} from 'vitest';

import createAgentFlowEdges, {
    AgentFlowEdgeDataI,
    getEntryAgentNames,
    getSpringAgentTools,
    withAgentFlow,
} from '../createAgentFlowEdges';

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

describe('getEntryAgentNames', () => {
    const entries = (groupType: string, parameters = {}) =>
        getEntryAgentNames(group('group', groupType, [agent('first'), agent('second')], parameters));

    it('returns the agents a group can start with', () => {
        expect(entries('sequence')).toEqual(['first']);
        expect(entries('loop')).toEqual(['first']);
        expect(entries('parallel')).toEqual(['first', 'second']);
        expect(entries('conditional', {branches: [{to: 'second'}]})).toEqual(['second']);
        expect(entries('graph')).toEqual(['first']);
        expect(entries('graph', {startNode: 'second'})).toEqual(['second']);
        expect(entries('graph', {startNode: 'missing'})).toEqual([]);
    });

    it('includes the groups inside the container and ignores other components', () => {
        const clusterElements = {agents: [agent('triage'), group('checks', 'parallel', [agent('a'), agent('b')])]};

        expect(getEntryAgentNames({clusterElements, type: 'springAgent/v1/run'})).toEqual(['triage', 'a', 'b']);
        expect(getEntryAgentNames({clusterElements, type: 'aiAgent/v1/chat'})).toEqual([]);
    });
});

describe('withAgentFlow', () => {
    it('points to the first agent, hides the line to a following one and keeps the others', () => {
        const members = [agent('writer'), agent('critic'), agent('unused')];
        const parameters = {
            transitions: [
                {from: 'writer', to: 'critic'},
                {from: 'unused', to: 'unused'},
            ],
        };
        const clusterElements = {agents: members};
        const type = 'springAgent/v1/graph';

        const [writerEdge, criticEdge, unusedEdge, modelEdge] = withAgentFlow(
            ['writer', 'critic', 'unused', 'model_1'].map((target) => ({id: target, source: 'review', target})),
            createAgentFlowEdges({clusterElements, groupName: 'review', parameters, type}),
            getEntryAgentNames({clusterElements, parameters, type})
        );

        expect(writerEdge.markerEnd).toBeDefined();
        expect(writerEdge.hidden).toBeUndefined();
        expect(criticEdge.hidden).toBe(true);
        expect(unusedEdge).toEqual({id: 'unused', source: 'review', target: 'unused'});
        expect(modelEdge).toEqual({id: 'model_1', source: 'review', target: 'model_1'});
    });
});

describe('getSpringAgentTools', () => {
    it('finds the Spring Agents that are a tool, at any depth', () => {
        const experts = group('experts', 'springAgent', [agent('reader'), agent('writer')]);

        const gate = {clusterElements: {tools: [experts]}, name: 'gate', type: 'aiAgentUtils/v1/approvalToolGate'};

        const helper = {...agent('helper'), clusterElements: {tools: [group('inner', 'springAgent', [])]}};

        expect(
            getSpringAgentTools({
                agents: [group('steps', 'sequence', [helper])],
                model: {name: 'model', type: 'openAi/v1/model'},
                tools: [gate],
            }).map((element) => element.name)
        ).toEqual(['inner', 'experts']);

        expect(describeEdges(experts.clusterElements!, experts.type)).toEqual(['reader>writer']);
    });
});
