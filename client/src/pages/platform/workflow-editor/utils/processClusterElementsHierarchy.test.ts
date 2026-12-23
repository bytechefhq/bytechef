import {describe, expect, it} from 'vitest';

import processClusterElementsHierarchy from './processClusterElementsHierarchy';

const tool = {name: 'slack_1', type: 'slack/v1/sendMessage'};

const addTool = (agent: {clusterElements?: Record<string, never>; name: string; type: string}) =>
    processClusterElementsHierarchy({
        clusterElementData: tool,
        clusterElements: {agents: [agent]},
        elementType: 'tools',
        isMultipleElements: true,
        mainRootId: 'springAgent_1',
        sourceNodeId: 'agent_1',
    });

describe('processClusterElementsHierarchy', () => {
    it('adds an element to a list item that holds none yet', () => {
        const agent = {name: 'agent_1', type: 'springAgent/v1/agent'};

        const expected = {
            nestedClusterElements: {agents: [{...agent, clusterElements: {tools: [tool]}}]},
            parentFound: true,
        };

        expect(addTool(agent)).toEqual(expected);
        expect(addTool({...agent, clusterElements: {}})).toEqual(expected);
    });
});
