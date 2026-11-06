import {describe, expect, it} from 'vitest';

import {getAssetFileContentUrl} from '../assetFileContentUrl';

describe('getAssetFileContentUrl', () => {
    it('returns the plain content URL', () => {
        expect(getAssetFileContentUrl('1')).toBe('/api/automation/internal/asset-files/1/content');
    });

    it('adds the inline disposition and the content revision', () => {
        expect(getAssetFileContentUrl('1', {contentRevision: '42', inline: true})).toBe(
            '/api/automation/internal/asset-files/1/content?disposition=inline&revision=42'
        );
    });
});
