import {describe, expect, it} from 'vitest';

import hasNewerPublishedVersion from '../hasNewerPublishedVersion';

describe('hasNewerPublishedVersion', () => {
    it('is true when a published version is newer than the current one', () => {
        expect(
            hasNewerPublishedVersion(
                [
                    {status: 'PUBLISHED', version: 2},
                    {status: 'PUBLISHED', version: 3},
                ],
                2
            )
        ).toBe(true);
    });

    it('ignores newer drafts', () => {
        expect(
            hasNewerPublishedVersion(
                [
                    {status: 'PUBLISHED', version: 2},
                    {status: 'DRAFT', version: 3},
                ],
                2
            )
        ).toBe(false);
    });

    it('is false when the current version is the newest published one', () => {
        expect(hasNewerPublishedVersion([{status: 'PUBLISHED', version: 3}], 3)).toBe(false);
    });

    it('is false without a current version or without versions', () => {
        expect(hasNewerPublishedVersion([{status: 'PUBLISHED', version: 3}], null)).toBe(false);
        expect(hasNewerPublishedVersion(undefined, 1)).toBe(false);
    });
});
