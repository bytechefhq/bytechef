import {SKELETON_DELAY_MS} from '@/shared/layout/useSkeletonDelayPassed';
import {act, render, screen} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {ListTableSkeleton} from '../ListTable';

const renderSkeleton = () =>
    render(
        <ListTableSkeleton
            columnHeader={null}
            label="Loading rules"
            renderSkeletonRow={() => <span />}
            rowGridClassName="grid"
        />
    );

describe('ListTableSkeleton', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('stays hidden until the delay has passed, so a quick load does not flash it', () => {
        window.history.pushState({}, '', '/table-skeleton-delay');

        renderSkeleton();

        expect(screen.getByLabelText('Loading rules')).toHaveClass('invisible');

        act(() => {
            vi.advanceTimersByTime(SKELETON_DELAY_MS);
        });

        expect(screen.getByLabelText('Loading rules')).not.toHaveClass('invisible');
    });

    it('does not start the delay again when it replaces another skeleton of the same page', () => {
        window.history.pushState({}, '', '/table-skeleton-same-page');

        const {unmount} = renderSkeleton();

        act(() => {
            vi.advanceTimersByTime(SKELETON_DELAY_MS);
        });

        unmount();

        renderSkeleton();

        expect(screen.getByLabelText('Loading rules')).not.toHaveClass('invisible');
    });
});
