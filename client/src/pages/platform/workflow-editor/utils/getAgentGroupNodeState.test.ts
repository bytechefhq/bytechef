import {ClusterElementsType} from '@/shared/types';
import {describe, expect, it} from 'vitest';

import {WorkflowTestNodeStateI} from '../stores/useWorkflowEditorStore';
import getAgentGroupNodeState from './getAgentGroupNodeState';

const agent = (name: string, clusterElements?: object) => ({clusterElements, name, type: 'springAgent/v1/agent'});

const group = {
    agents: [agent('writer', {tools: [agent('search')]}), agent('team', {agents: [agent('critic')]})],
} as unknown as ClusterElementsType;

const getStatus = (statuses: Record<string, WorkflowTestNodeStateI['status']>) =>
    getAgentGroupNodeState(
        group,
        Object.fromEntries(Object.entries(statuses).map(([name, status]) => [name, {status}]))
    )?.status;

describe('getAgentGroupNodeState', () => {
    it('has no state before an agent of the group runs', () => {
        expect(getStatus({})).toBeUndefined();
        expect(getStatus({other: 'COMPLETED', search: 'FAILED'})).toBeUndefined();
        expect(getAgentGroupNodeState(undefined, {writer: {status: 'RUNNING'}})).toBeUndefined();
    });

    it('runs while an agent runs, also one of a nested group', () => {
        expect(getStatus({critic: 'RUNNING', writer: 'COMPLETED'})).toBe('RUNNING');
    });

    it('is completed when the agents that ran are completed', () => {
        expect(getStatus({writer: 'COMPLETED'})).toBe('COMPLETED');
    });

    it('fails with one of its agents', () => {
        expect(getStatus({critic: 'FAILED', writer: 'RUNNING'})).toBe('FAILED');
    });
});
