import {renderHook} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useKnowledgeBasesListPath from '../useKnowledgeBasesListPath';

const hoisted = vi.hoisted(() => ({enabledFlags: [] as string[]}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => (flag: string) => hoisted.enabledFlags.includes(flag),
}));

describe('useKnowledgeBasesListPath', () => {
    beforeEach(() => {
        hoisted.enabledFlags = [];
    });

    it('points at the current list while the redesigned lists are off', () => {
        const {result} = renderHook(() => useKnowledgeBasesListPath());

        expect(result.current).toBe('/automation/knowledge-bases');
    });

    it('points at the redesigned list behind ff-7980', () => {
        hoisted.enabledFlags = ['ff-7980'];

        const {result} = renderHook(() => useKnowledgeBasesListPath());

        expect(result.current).toBe('/automation/knowledge-bases2');
    });
});
