import {describe, expect, it} from 'vitest';

import parseFrontmatter from '../parseFrontmatter';

const getDescription = (field: string) =>
    parseFrontmatter(`---\nname: notes\n${field}\n---\n\nText`).frontmatter?.description;

describe('parseFrontmatter', () => {
    it.each([
        ['description: Plain text', 'Plain text'],
        ['description: "Double quoted"', 'Double quoted'],
        ["description: 'It''s quoted'", "It's quoted"],
        ['description: >\n  First line\n  second line', 'First line second line'],
        ['description: 2026-12-31', '2026-12-31'],
        ['description: Use when: always', 'Use when: always'],
    ])('reads %s', (field, description) => {
        expect(getDescription(field)).toBe(description);
    });

    it('reads Windows line endings', () => {
        expect(parseFrontmatter('---\r\nname: notes\r\n---\r\nText')).toEqual({
            body: 'Text',
            frontmatter: {name: 'notes'},
            rawFrontmatter: 'name: notes',
        });
    });

    it('returns the whole content without frontmatter', () => {
        expect(parseFrontmatter('Text')).toEqual({body: 'Text', frontmatter: null, rawFrontmatter: null});
    });
});
