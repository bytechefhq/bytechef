import {describe, expect, it} from 'vitest';

import {isByteChefPicture} from '@/utils/markdown-picture-utils';

const ORIGIN = 'https://bytechef.example.com';
const PAGE = `${ORIGIN}/automation/chats/1`;

describe('isByteChefPicture', () => {
    it.each([
        ['/icons/slack.svg', true],
        [`${ORIGIN}/file-entries/abc/content`, true],
        ['/api/automation/internal/asset-files/5/content', true],
        ['/api/automation/asset-files/public/token', true],
        [' /icons/slack.svg', true],
        ['/api/automation/internal/asset-files/5', false],
        ['https://attacker.example/a.png?q=secret', false],
        ['//attacker.example/icons/a.png', false],
        ['https://bytechef.example.com:8443/icons/a.png', false],
        ['/webhooks/abc?q=secret', false],
        ['/icons/../webhooks/abc', false],
        ['/icons/%2e%2e/webhooks/abc', false],
        ['/icons/..%2fwebhooks/abc.svg', false],
        ['/icons/%2E%2E%2Fwebhooks/abc.svg', false],
        ['/icons/..%5cwebhooks/abc.svg', false],
        ['/icons\\..\\webhooks\\abc', false],
        ['/ICONS/slack.svg', false],
        ['javascript:alert(1)', false],
        ['http://[', false],
        ['', false],
        [undefined, false],
        ['//attacker.example/icons/a.svg', false],
        ['https://bytechef.example.com:8443/icons/a.svg', false],
        ['/icons/..%252fwebhooks/abc.svg', false],
    ])('says whether %s is a picture of ByteChef', (address, expected) => {
        expect(isByteChefPicture(address, ORIGIN, PAGE)).toBe(expected);
    });

    it.each([
        ['/icons/a.svg', false],
        ['https://bytechef.example.com/icons/a.svg', true],
    ])('says whether %s is a picture of ByteChef on a page of another site', (address, expected) => {
        expect(isByteChefPicture(address, ORIGIN, 'https://shop.example/help')).toBe(expected);
    });

    it('allows no picture when the origin of ByteChef is unknown', () => {
        expect(isByteChefPicture('/icons/a.svg', '', PAGE)).toBe(false);
    });
});
