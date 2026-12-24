import {describe, expect, it} from 'vitest';

import {toOpenableAddress} from '../openableAddress';

const OWN_ADDRESSES = ['http://localhost:3000', 'https://bytechef.example.com/base'];

describe('toOpenableAddress', () => {
    it.each(['https://example.com/', 'mailto:ana@example.com', 'https://docs.bytechef.example.com/'])(
        'accepts %j',
        (address) => {
            expect(toOpenableAddress(address, OWN_ADDRESSES)?.href).toBe(address);
        }
    );

    it.each([
        'http://localhost:3000/x',
        'http://localhost:9555/',
        'https://BYTECHEF.example.com/automation',
        'http://bytechef.example.com:8080/',
        'https://bytechef.example.com./',
    ])('refuses %j, an address of ByteChef', (address) => {
        expect(toOpenableAddress(address, OWN_ADDRESSES)).toBeUndefined();
    });

    it('refuses an address of ByteChef that is configured with a final dot', () => {
        expect(toOpenableAddress('https://bytechef.example.com/', ['https://bytechef.example.com./'])).toBeUndefined();
    });

    it.each([
        '',
        '/requests/5',
        'javascript:alert(1)',
        'data:text/html,x',
        'https://ana@example.com/',
        `https://example.com/${'a'.repeat(2000)}`,
        5,
        null,
        undefined,
        {},
    ])('refuses %j, which is not the address of a link', (address) => {
        expect(toOpenableAddress(address, OWN_ADDRESSES)).toBeUndefined();
    });

    it.each([undefined, '', 'bytechef.example.com', 'localhost:3000'])(
        'skips the own address %j, which names no host',
        (ownAddress) => {
            expect(toOpenableAddress('https://example.com/', [ownAddress])?.href).toBe('https://example.com/');
            expect(toOpenableAddress('mailto:ana@example.com', [ownAddress])?.href).toBe('mailto:ana@example.com');
            expect(toOpenableAddress('http://localhost/', [ownAddress, 'http://localhost:3000'])).toBeUndefined();
        }
    );
});
