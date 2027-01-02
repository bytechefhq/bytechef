import {describe, expect, it} from 'vitest';

import {readOpenedApp} from '../readOpenedApp';

const OPENED_APP = {appId: 7, name: 'Orders', previewAddress: 'https://host/app-viewer.html?instance=70&mode=preview'};

describe('readOpenedApp', () => {
    it('reads the structured answer, and the text when a host leaves the structure out', () => {
        expect(readOpenedApp({structuredContent: OPENED_APP})).toEqual(OPENED_APP);
        expect(readOpenedApp({content: [{text: JSON.stringify(OPENED_APP), type: 'text'}]})).toEqual(OPENED_APP);
    });

    it.each(['/app-viewer.html?instance=70', 'javascript:alert(1)', null])(
        'offers no address for %j',
        (previewAddress) => {
            expect(readOpenedApp({structuredContent: {...OPENED_APP, previewAddress}})).toEqual({
                appId: 7,
                name: 'Orders',
            });
        }
    );

    it.each([{}, {appId: '7', name: 'Orders'}, {appId: 7}])('refuses %j', (structuredContent) => {
        expect(readOpenedApp({structuredContent})).toBeUndefined();
    });
});
