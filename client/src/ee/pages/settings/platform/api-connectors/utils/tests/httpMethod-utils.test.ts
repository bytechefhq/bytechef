import {HttpMethod} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {getHttpMethodBadgeColor} from '../httpMethod-utils';

describe('getHttpMethodBadgeColor', () => {
    it.each([
        [HttpMethod.Get, 'bg-surface-brand-secondary text-content-brand-primary'],
        [HttpMethod.Post, 'bg-surface-success-secondary text-content-success-primary'],
        [HttpMethod.Put, 'bg-surface-warning-secondary text-content-warning-primary'],
        [HttpMethod.Patch, 'bg-orange-50 text-orange-700 dark:bg-orange-950 dark:text-orange-400'],
        [HttpMethod.Delete, 'bg-surface-destructive-secondary text-content-destructive-primary'],
    ])('colours %s', (method, expectedClasses) => {
        expect(getHttpMethodBadgeColor(method)).toBe(expectedClasses);
    });

    it('matches the method case-insensitively', () => {
        expect(getHttpMethodBadgeColor('get')).toBe(getHttpMethodBadgeColor('GET'));
    });

    it('falls back to a neutral colour for an unknown or missing method', () => {
        const neutralClasses = 'bg-surface-neutral-secondary text-content-neutral-primary';

        expect(getHttpMethodBadgeColor('OPTIONS')).toBe(neutralClasses);
        expect(getHttpMethodBadgeColor(null)).toBe(neutralClasses);
        expect(getHttpMethodBadgeColor()).toBe(neutralClasses);
    });
});
