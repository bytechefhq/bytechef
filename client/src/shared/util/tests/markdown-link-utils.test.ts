import {getLinkTarget} from '@/shared/util/markdown-link-utils';
import {describe, expect, it} from 'vitest';

const PAGE = 'https://bytechef.example.com/automation/chats/1';

describe('getLinkTarget', () => {
    it.each([
        ['https://other.example/page', true],
        ['http://other.example', true],
        ['//other.example/page', true],
        ['/automation/projects', true],
        ['projects', true],
        ['?tab=2', true],
        ['/automation/chats/1#section', true],
        ['#section', false],
        [' #section', false],
        ['#user-content-fn-1', false],
        ['#', false],
        ['mailto:ana@example.com', false],
        ['tel:+38511234567', false],
        ['http://[', false],
        ['', false],
        [undefined, false],
    ])('says whether %s opens in a new tab', (address, expected) => {
        expect(getLinkTarget(address, PAGE)).toEqual(
            expected ? {rel: 'noopener noreferrer', target: '_blank'} : undefined
        );
    });
});
