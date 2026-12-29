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
        ['/icons/..%2fwebhooks%2fabc.svg', false],
        ['/icons/..%2Fwebhooks%2Fabc.svg', false],
        ['/icons/..%5cwebhooks%5cabc.svg', false],
        ['/icons/..%252fwebhooks%252fabc.svg', false],
        ['/file-entries/..%2f..%2fwebhooks%2fabc/content', false],
        ['http://bytechef.example.com/icons/a.svg', false],
        ['https://evilbytechef.example.com/icons/a.svg', false],
        ['/icons/a.png', false],
        ['/icons/a/b.svg', false],
        ['/icons/a.svg/x', false],
        ['/x/icons/a.svg', false],
        ['/file-entries/abc', false],
        ['/api/other/1/content', false],
        ['/icons/%2e%2ewebhooks.svg', false],
        ['/icons/slack-svg', false],
        ['/x/api/automation/internal/asset-files/5/content', false],
        ['/api/automation/internal/asset-files/5/content/x', false],
        ['/api/automation/internal/asset-files/5/x/content', false],
        ['/x/api/automation/asset-files/public/token', false],
        ['/api/automation/asset-files/public/token/x', false],
        ['/x/file-entries/abc/content', false],
        ['/file-entries/abc/content/x', false],
        ['/file-entries/abc/x/content', false],
    ])('says whether %s is a picture of ByteChef', (address, expected) => {
        expect(isByteChefPicture(address, ORIGIN, PAGE)).toBe(expected);
    });

    it('allows no empty address on a page that has the address of a picture', () => {
        expect(isByteChefPicture('', ORIGIN, `${ORIGIN}/icons/a.svg`)).toBe(false);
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
