import {describe, expect, it} from 'vitest';

import {extractSourceData} from '../extractSourceData';

describe('extractSourceData', () => {
    it('reads the source with its optional name and language', () => {
        expect(extractSourceData({language: 'javascript', name: 'a.js', source: '({})'})).toEqual({
            language: 'javascript',
            name: 'a.js',
            source: '({})',
        });
        expect(extractSourceData({language: 1, source: 'x'})).toEqual({
            language: undefined,
            name: undefined,
            source: 'x',
        });
    });

    it('rejects content without a source string', () => {
        expect(extractSourceData(undefined)).toBeUndefined();
        expect(extractSourceData(['source'])).toBeUndefined();
        expect(extractSourceData({content: 'x'})).toBeUndefined();
        expect(extractSourceData({source: 1})).toBeUndefined();
    });
});
