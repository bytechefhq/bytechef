import {describe, expect, it} from 'vitest';

import getAiSkillFileChanges from '../getAiSkillFileChanges';

const file = (path: string, contentHash: string, binary = false) => ({binary, contentHash, path});

describe('getAiSkillFileChanges', () => {
    it('lists added, changed and removed files by path and leaves out equal ones', () => {
        expect(
            getAiSkillFileChanges(
                [file('same.md', '1'), file('removed.md', '1'), file('SKILL.md', '1'), file('logo.png', '1', true)],
                [file('same.md', '1'), file('added.md', '1'), file('SKILL.md', '2'), file('logo.png', '2')]
            )
        ).toEqual([
            {binary: false, changeType: 'added', path: 'added.md'},
            {binary: true, changeType: 'changed', path: 'logo.png'},
            {binary: false, changeType: 'removed', path: 'removed.md'},
            {binary: false, changeType: 'changed', path: 'SKILL.md'},
        ]);
    });
});
