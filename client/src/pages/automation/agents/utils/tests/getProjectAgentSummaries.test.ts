import getProjectAgentSummaries from '@/pages/automation/agents/utils/getProjectAgentSummaries';
import {describe, expect, it} from 'vitest';

describe('getProjectAgentSummaries', () => {
    it('counts agents per project and keeps the path of the first one listed', () => {
        const summaries = getProjectAgentSummaries([
            {id: '22', projectId: '7'},
            {id: '23', projectId: '8'},
            {id: '21', projectId: '7'},
        ]);

        expect(summaries.get(7)).toEqual({count: 2, firstAgentPath: '/automation/projects/7/agents/22'});
        expect(summaries.get(8)).toEqual({count: 1, firstAgentPath: '/automation/projects/8/agents/23'});
        expect(summaries.has(9)).toBe(false);
    });
});
