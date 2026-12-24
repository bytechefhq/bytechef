import {describe, expect, it} from 'vitest';

import {parseLinkAddress} from '../linkAddress';

describe('parseLinkAddress', () => {
    it.each([
        ['https://example.com/a?b=c#d', 'https://example.com/a?b=c#d'],
        ['HTTP://Example.com', 'http://example.com/'],
        ['mailto:ana@example.com?subject=Hi', 'mailto:ana@example.com?subject=Hi'],
        ['https://b\u00fccher.example/', 'https://xn--bcher-kva.example/'],
        [' https://example.com/\n', 'https://example.com/'],
    ])('accepts %j', (address, href) => {
        expect(parseLinkAddress(address)?.href).toBe(href);
    });

    it.each([
        '',
        '/requests/5',
        'example.com',
        '//example.com',
        'javascript:alert(1)',
        'data:text/html,x',
        'blob:https://example.com/1',
        'file:///etc/passwd',
        'tel:123',
        'https://ana@example.com/',
        'https://:x@example.com/',
        'mailto:',
        'https://',
        `https://example.com/${'a'.repeat(2000)}`,
        `https://example.com/${'\u00e4'.repeat(500)}`,
        5,
        null,
        undefined,
        {},
        ['https://example.com'],
    ])('refuses %j', (address) => {
        expect(parseLinkAddress(address)).toBeUndefined();
    });
});
