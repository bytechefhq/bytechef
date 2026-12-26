import {describe, expect, it} from 'vitest';

import {formatDataTableFile, isDataTableFile} from '../formatDataTableFile';

const FILE = {id: 'f1', isPicture: false, name: 'plan.pdf', type: 'application/pdf'};

describe('formatDataTableFile', () => {
    it.each([
        [2_048, 'plan.pdf (2.0 KB)'],
        [0, 'plan.pdf (0 B)'],
        [null, 'plan.pdf'],
        [undefined, 'plan.pdf'],
    ])('formats a file with the size %s', (size, text) => {
        expect(formatDataTableFile({...FILE, size})).toBe(text);
    });
});

describe('isDataTableFile', () => {
    it.each([0, 2_048, null, undefined])('recognizes a file with the size %s', (size) => {
        expect(isDataTableFile({...FILE, size})).toBe(true);
    });

    it.each([null, 'plan.pdf', {id: '5', values: {name: 'Acme'}}, {...FILE, size: '2 KB'}, {name: 'a', size: 1}])(
        'does not take %j for a file',
        (value) => {
            expect(isDataTableFile(value)).toBe(false);
        }
    );
});
