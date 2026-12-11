import {describe, expect, it} from 'vitest';

import createDraftSkillName from '../createDraftSkillName';

describe('createDraftSkillName', () => {
    it('turns the brief into a valid hyphenated skill name with the unique suffix', () => {
        expect(createDraftSkillName('Pero Perić!', 'abc')).toBe('pero-peri-abc');
    });

    it('keeps the slug within the length limit without a trailing separator', () => {
        const name = createDraftSkillName('summarize every support ticket thread into a short status update', 'x1');

        expect(name).toBe('summarize-every-support-ticket-thread-in-x1');
        expect(name).toMatch(/^[a-z0-9]+(-[a-z0-9]+)*$/);
    });

    it('falls back to a generic name when the brief has no letters or digits', () => {
        expect(createDraftSkillName('!!! ???', 'x1')).toBe('new-skill-x1');
    });
});
