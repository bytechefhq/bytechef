import {describe, expect, it} from 'vitest';

import {toVisibleSource} from '../byteChefAppSourceText';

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
});
