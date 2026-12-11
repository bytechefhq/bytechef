import {describe, expect, it} from 'vitest';

import deriveAiSkillName from '../deriveAiSkillName';

describe('deriveAiSkillName', () => {
    it('builds the name from the first words of the prompt', () => {
        expect(deriveAiSkillName('Summarize a support ticket thread into a short status update')).toBe(
            'Summarize a support ticket thread into'
        );
    });

    it('drops characters the server rejects in a skill name', () => {
        expect(deriveAiSkillName('  Parse   CSV-files, then e-mail the totals!')).toBe('Parse CSV files then e mail');
    });

    it('stays within the 64 character limit', () => {
        const name = deriveAiSkillName(`${'a'.repeat(40)} ${'b'.repeat(30)}`);

        expect(name).toBe('a'.repeat(40));
    });

    it('falls back to a default name when the prompt has no letters or digits', () => {
        expect(deriveAiSkillName('??? !!!')).toBe('New Skill');
    });
});
