import {describe, expect, it} from 'vitest';

import {extractFileData} from '../extractFileData';

describe('extractFileData', () => {
    it('maps the mime type to a highlight language', () => {
        expect(extractFileData({content: '{}', mimeType: 'application/json', name: 'a.json'})).toEqual({
            language: 'json',
            name: 'a.json',
            source: '{}',
        });
        expect(extractFileData({content: 'x', mimeType: 'application/octet-stream'})).toEqual({
            language: undefined,
            name: undefined,
            source: 'x',
        });
    });

    it('rejects content without a text body', () => {
        expect(extractFileData(undefined)).toBeUndefined();
        expect(extractFileData({name: 'a.txt'})).toBeUndefined();
    });
});
