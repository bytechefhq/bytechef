import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useProjectAppPublishReview from '../useProjectAppPublishReview';

const hoisted = vi.hoisted(() => ({
    contentKey: 'app:5f1c:outdated:9a8b',
    failing: false,
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 7}),
}));

vi.mock('@/shared/edition/useEeEdition', () => ({default: () => true}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({useHasWorkspaceScope: () => true}));

vi.mock('@/shared/middleware/graphql', () => ({
    useProjectAppPublishReviewQuery: () => ({
        data: hoisted.failing
            ? undefined
            : {projectAppPublishReview: [{appId: '5', contentKey: hoisted.contentKey, state: 'CHANGED'}]},
        isError: hoisted.failing,
        refetch: vi.fn(),
    }),
}));

describe('useProjectAppPublishReview', () => {
    beforeEach(() => {
        hoisted.contentKey = 'app:5f1c:outdated:9a8b';
        hoisted.failing = false;
    });

    it('asks again when the content key of a review changes', () => {
        const {rerender, result} = renderHook(() => useProjectAppPublishReview(3));

        act(() => result.current.toggleContentKey('app:5f1c:outdated:9a8b', true));

        expect(result.current.acknowledgedContentKeys).toEqual(['app:5f1c:outdated:9a8b']);
        expect(result.current.blocked).toBe(false);

        hoisted.contentKey = 'app:5f1c:outdated:7c6d';

        rerender();

        expect(result.current.acknowledgedContentKeys).toEqual([]);
        expect(result.current.blocked).toBe(true);
    });

    it('reports a review that could not be loaded', () => {
        hoisted.failing = true;

        const {result} = renderHook(() => useProjectAppPublishReview(3));

        expect(result.current.reviewFailed).toBe(true);
    });
});
