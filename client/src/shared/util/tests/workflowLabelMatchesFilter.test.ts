import {describe, expect, it} from 'vitest';

import workflowLabelMatchesFilter from '../workflowLabelMatchesFilter';

describe('workflowLabelMatchesFilter', () => {
    it('matches every label when the filter query is blank', () => {
        expect(workflowLabelMatchesFilter('Auto Respond', '   ')).toBe(true);
        expect(workflowLabelMatchesFilter(undefined, '')).toBe(true);
    });

    it('matches a label containing the trimmed filter query, ignoring case', () => {
        expect(workflowLabelMatchesFilter('HNB FI CSV', '  hnb fi ')).toBe(true);
    });

    it('does not match a label without the filter query or a missing label', () => {
        expect(workflowLabelMatchesFilter('Auto Respond', 'invoice')).toBe(false);
        expect(workflowLabelMatchesFilter(undefined, 'invoice')).toBe(false);
    });
});
