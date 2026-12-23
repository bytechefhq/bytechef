import {describe, expect, it} from 'vitest';

import {describeHiddenCharacters, toVisibleName, toVisibleSource} from '../byteChefAppSourceText';

describe('toVisibleSource', () => {
    it('leaves ordinary source alone', () => {
        const source = 'export default function App() {\r\n\treturn <p>Grüße 👋</p>;\n}\n';

        expect(toVisibleSource(source)).toEqual({hiddenCharacterCount: 0, text: source});
    });

    it.each([
        ['‮', '<U+202E>'],
        ['⁦', '<U+2066>'],
        ['​', '<U+200B>'],
        ['‍', '<U+200D>'],
        ['﻿', '<U+FEFF>'],
        ['­', '<U+00AD>'],
        [' ', '<U+00A0>'],
        [' ', '<U+2028>'],
        ['ㅤ', '<U+3164>'],
        ['️', '<U+FE0F>'],
        ['\u0000', '<U+0000>'],
        ['\u001B', '<U+001B>'],
        ['\u0085', '<U+0085>'],
        ['\u{E0041}', '<U+E0041>'],
        ['\u{E0100}', '<U+E0100>'],
    ])('shows %j as %s', (character, marker) => {
        expect(toVisibleSource(`a${character}b`)).toEqual({hiddenCharacterCount: 1, text: `a${marker}b`});
    });

    it('shows a carriage return that does not end a line', () => {
        expect(toVisibleSource('a\rb\r\n')).toEqual({hiddenCharacterCount: 1, text: 'a<U+000D>b\r\n'});
    });

    it('marks a literal marker start so it cannot pass for a marker', () => {
        expect(toVisibleSource('const label = "<U+202E>";\n')).toEqual({
            hiddenCharacterCount: 1,
            text: 'const label = "<U+003C>U+202E>";\n',
        });
    });

    it('leaves a < that does not start <U+ alone', () => {
        const source = 'const tag = <u+b>{a < b}</u+b>;\n';

        expect(toVisibleSource(source)).toEqual({hiddenCharacterCount: 0, text: source});
    });
});

describe('describeHiddenCharacters', () => {
    it('says nothing when no character is marked', () => {
        expect(describeHiddenCharacters(0)).toBeUndefined();
    });

    it.each([
        [1, 'The file has 1 character shown as <U+code point>'],
        [3, 'The file has 3 characters shown as <U+code point>'],
    ])('counts %i marked characters', (count, start) => {
        expect(describeHiddenCharacters(count)).toContain(start);
    });
});

describe('toVisibleName', () => {
    it('marks line breaks and tabs too, because a name has one line', () => {
        expect(toVisibleName('Pay\u202Eroll\r\nApproved\t')).toBe('Pay<U+202E>roll<U+000D><U+000A>Approved<U+0009>');
    });

    it('leaves an ordinary name alone', () => {
        expect(toVisibleName('Grüße <b>an</b> 日本')).toBe('Grüße <b>an</b> 日本');
    });
});
