import {ClusterElementItemType, ClusterElementsType} from '@/shared/types';
import {describe, expect, it} from 'vitest';

import {
    getApprovalGatePlacement,
    updateClusterElementParameters,
    wrapInApprovalGate,
} from '../clusterElementApprovalGate';

const MCP_CLIENT: ClusterElementItemType = {
    label: 'Notion',
    metadata: {ui: {nodePosition: {x: 1, y: 2}}},
    name: 'mcpClient_1',
    parameters: {toolFilterType: 'permissions', writeToolsPermission: 'ask'},
    type: 'mcpClient/v1/mcpTools',
};

const GATE: ClusterElementItemType = {
    name: 'aiAgentUtils_1',
    parameters: {name: 'Approval gate'},
    type: 'aiAgentUtils/v1/approvalToolGate',
};

const GMAIL: ClusterElementItemType = {name: 'gmail_1', type: 'gmail/v1/sendEmail'};
const SLACK: ClusterElementItemType = {name: 'slack_1', type: 'slack/v1/sendMessage'};

const ON_AGENT: ClusterElementsType = {
    model: {name: 'openAi_1', type: 'openAi/v1/model'},
    tools: [GMAIL, MCP_CLIENT, SLACK],
};

const inGate = (element: ClusterElementItemType): ClusterElementItemType => ({
    ...GATE,
    clusterElements: {tools: [element]},
});

const inSubagent = (element: ClusterElementItemType): ClusterElementItemType => ({
    clusterElements: {
        subagent: [{clusterElements: {tools: [element]}, name: 'subagent_1', type: 'aiAgentUtils/v1/subagent'}],
    },
    name: 'taskTool_1',
    type: 'aiAgentUtils/v1/taskTool',
});

const inNestedAgent = (element: ClusterElementItemType): ClusterElementItemType => ({
    clusterElements: {model: null, tools: [element]},
    name: 'aiAgent_2',
    type: 'aiAgent/v1/chat',
});

describe('getApprovalGatePlacement', () => {
    it.each([
        ['ungated', 'directly on the agent', ON_AGENT],
        ['gated', 'in a gate', {tools: [GMAIL, inGate(MCP_CLIENT)]}],
        ['subagent', 'under a subagent', {tools: [inSubagent(MCP_CLIENT)]}],
        ['subagent', 'in a gate under a subagent', {tools: [inSubagent(inGate(MCP_CLIENT))]}],
        ['subagent', 'under a subagent in a gate', {tools: [inGate(inSubagent(MCP_CLIENT))]}],
        ['ungated', 'on a nested agent', {tools: [inNestedAgent(MCP_CLIENT)]}],
        ['gated', 'in a gate of a nested agent', {tools: [inNestedAgent(inGate(MCP_CLIENT))]}],
        ['ungated', 'next to a gate', {tools: [inGate(GMAIL), MCP_CLIENT]}],
    ])('is %s for an element %s', (placement, _description, clusterElements) => {
        expect(getApprovalGatePlacement(clusterElements as ClusterElementsType, 'mcpClient_1')).toBe(placement);
    });
});

describe('wrapInApprovalGate', () => {
    it('puts the gate in the place of the element and the unchanged element in the gate', () => {
        const original = structuredClone(ON_AGENT);

        expect(wrapInApprovalGate(ON_AGENT, 'mcpClient_1', GATE)).toEqual({
            model: ON_AGENT.model,
            tools: [GMAIL, {...GATE, clusterElements: {tools: [MCP_CLIENT]}}, SLACK],
        });

        expect(ON_AGENT).toEqual(original);
    });

    it('wraps an element of a nested agent', () => {
        expect(wrapInApprovalGate({tools: [inNestedAgent(MCP_CLIENT)]}, 'mcpClient_1', GATE)).toEqual({
            tools: [inNestedAgent(inGate(MCP_CLIENT))],
        });
    });

    it('changes nothing for an unknown element', () => {
        expect(wrapInApprovalGate(ON_AGENT, 'mcpClient_9', GATE)).toEqual(ON_AGENT);
    });
});

describe('updateClusterElementParameters', () => {
    it('replaces the parameters of the element only, at any depth', () => {
        const parameters = {toolFilterType: 'permissions'};

        expect(updateClusterElementParameters({tools: [GMAIL, inGate(MCP_CLIENT)]}, 'mcpClient_1', parameters)).toEqual(
            {tools: [GMAIL, inGate({...MCP_CLIENT, parameters})]}
        );
    });
});
