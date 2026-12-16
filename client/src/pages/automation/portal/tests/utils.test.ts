import {describe, expect, it} from 'vitest';

import {isLaunchableUrl, toLaunchableUrl} from '../utils';

describe('toLaunchableUrl', () => {
    it('keeps absolute http and https URLs', () => {
        expect(toLaunchableUrl('https://crm.example.com')).toBe('https://crm.example.com/');
        expect(toLaunchableUrl('http://localhost:5173/app')).toBe('http://localhost:5173/app');
    });

    it('accepts the viewer of an app run by ByteChef', () => {
        expect(toLaunchableUrl('/app-viewer.html?instance=21')).toBe('/app-viewer.html?instance=21');
        expect(toLaunchableUrl('/app-viewer.html?instance=1234567890123456789')).toBe(
            '/app-viewer.html?instance=1234567890123456789'
        );
        expect(isLaunchableUrl('/app-viewer.html?instance=21')).toBe(true);
    });

    it.each([
        '/app-viewer.html',
        '/app-viewer.html?instance=',
        '/app-viewer.html?instance=abc',
        '/app-viewer.html?instance=-1',
        '/app-viewer.html?instance=21&mode=preview',
        '/app-viewer.html?instance=21#x',
        '/app-viewer.html?instance=12345678901234567890',
        '/app-viewer.html/?instance=21',
        '//evil.example.com/app-viewer.html?instance=21',
        '/APP-VIEWER.HTML?instance=21',
        'app-viewer.html?instance=21',
        '/automation/projects',
        '/',
        ' /app-viewer.html?instance=21',
        '/app-viewer.html?instance=21\n',
    ])('refuses the relative URL %j', (url) => {
        expect(toLaunchableUrl(url)).toBeUndefined();
    });

    it.each(['javascript:alert(1)', 'data:text/html,hi', 'ftp://example.com', '', null, undefined])(
        'refuses %j',
        (url) => {
            expect(toLaunchableUrl(url)).toBeUndefined();
        }
    );
});
