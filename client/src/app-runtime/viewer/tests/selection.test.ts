import {describe, expect, it} from 'vitest';

import {describePart, findChatLine, findPart} from '../selection';

const ELEMENTS = [
    {line: 5, name: 'Page'},
    {line: 6, name: 'Card', parent: 0},
    {line: 7, name: 'Form', parent: 1},
    {line: 8, name: 'Button', parent: 2},
    {line: 8, name: 'Button', parent: 2},
    {line: 8, name: 'Picture', parent: 4},
    {line: 9, name: 'Chat', parent: 0},
];

describe('selection', () => {
    it('names the elements of a line and what they are in', () => {
        const part = findPart(ELEMENTS, 8)!;

        expect(part).toEqual({line: 8, names: ['Button', 'Picture'], parents: ['Form', 'Card', 'Page']});
        expect(describePart(part)).toBe('Button or Picture in Form in Card in Page');
    });

    it('names the column of a table', () => {
        expect(describePart({...findPart(ELEMENTS, 6, 'status')!})).toBe('Card in Page, column "status"');
    });

    it('finds nothing on a line where no element begins', () => {
        expect(findPart(ELEMENTS, 4)).toBeUndefined();
    });

    it('finds the chat', () => {
        expect(findChatLine(ELEMENTS)).toBe(9);
        expect(findChatLine([])).toBeUndefined();
    });
});
