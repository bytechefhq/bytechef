import {renderHook} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useIntegrationsListPath from '../useIntegrationsListPath';

const hoisted = vi.hoisted(() => ({enabledFlags: [] as string[]}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => (flag: string) => hoisted.enabledFlags.includes(flag),
}));

describe('useIntegrationsListPath', () => {
    beforeEach(() => {
        hoisted.enabledFlags = [];
    });

    it('points at the current list while the redesigned lists are off', () => {
        const {result} = renderHook(() => useIntegrationsListPath());

        expect(result.current).toBe('/embedded/integrations');
    });

    it('points at the redesigned list behind ff-7980', () => {
        hoisted.enabledFlags = ['ff-7980'];

        const {result} = renderHook(() => useIntegrationsListPath());

        expect(result.current).toBe('/embedded/integrations2');
    });
});
