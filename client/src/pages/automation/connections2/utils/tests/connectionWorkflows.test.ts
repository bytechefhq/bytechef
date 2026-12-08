import {describe, expect, it} from 'vitest';

import {type ConnectionWorkflowUsageI, countDistinctWorkflows, getWorkflowKey} from '../connectionWorkflows';

const createUsage = (
    id: string,
    usage: ConnectionWorkflowUsageI['usage'],
    workflowKey: string
): ConnectionWorkflowUsageI => ({id, parentName: 'Project', usage, workflowKey, workflowName: 'Workflow'});

describe('getWorkflowKey', () => {
    it('keys a workflow by project and uuid, and falls back to the name without a uuid', () => {
        expect(getWorkflowKey('1', 'Workflow', 'uuid-a')).toBe('1:uuid-a');
        expect(getWorkflowKey('1', 'Workflow', null)).toBe('1:Workflow');
        expect(getWorkflowKey('2', 'Workflow', undefined)).toBe('2:Workflow');
    });
});

describe('countDistinctWorkflows', () => {
    it('counts a workflow that is deployed and used for test runs once', () => {
        expect(
            countDistinctWorkflows([
                createUsage('10', 'DEPLOYMENT', '1:uuid-a'),
                createUsage('11', 'EDITOR', '1:uuid-a'),
                createUsage('12', 'DEPLOYMENT', '1:uuid-b'),
            ])
        ).toBe(2);
        expect(countDistinctWorkflows([])).toBe(0);
    });
});
