import useSkeletonDelayPassed, {SKELETON_DELAY_MS} from '@/shared/layout/useSkeletonDelayPassed';
import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const advance = (milliseconds: number) =>
    act(() => {
        vi.advanceTimersByTime(milliseconds);
    });

describe('useSkeletonDelayPassed', () => {
    beforeEach(() => {
        vi.useFakeTimers();

        vi.advanceTimersByTime(SKELETON_DELAY_MS * 10);
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('holds a skeleton back until the delay has passed', () => {
        const {result} = renderHook(() => useSkeletonDelayPassed());

        advance(SKELETON_DELAY_MS - 1);

        expect(result.current).toBe(false);

        advance(1);

        expect(result.current).toBe(true);
    });

    it('waits again when the same page starts another load', () => {
        const firstLoad = renderHook(() => useSkeletonDelayPassed());

        advance(SKELETON_DELAY_MS);

        firstLoad.unmount();

        advance(SKELETON_DELAY_MS);

        const secondLoad = renderHook(() => useSkeletonDelayPassed());

        expect(secondLoad.result.current).toBe(false);
    });

    it('keeps showing the placeholder when one skeleton replaces another that is already visible', () => {
        const fallback = renderHook(() => useSkeletonDelayPassed());

        advance(SKELETON_DELAY_MS);

        fallback.unmount();

        const page = renderHook(() => useSkeletonDelayPassed());

        expect(page.result.current).toBe(true);
    });

    it('gives the page a full delay of its own when it replaces a fallback that is still hidden', () => {
        const fallback = renderHook(() => useSkeletonDelayPassed());

        advance(SKELETON_DELAY_MS - 100);

        fallback.unmount();

        const page = renderHook(() => useSkeletonDelayPassed());

        advance(SKELETON_DELAY_MS - 1);

        expect(page.result.current).toBe(false);

        advance(1);

        expect(page.result.current).toBe(true);
    });
});
