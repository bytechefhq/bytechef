import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {SKELETON_DELAY_MS} from '@/shared/layout/useSkeletonDelayPassed';
import {act, render, screen, within} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {describe, expect, it, vi} from 'vitest';

import ListPageSkeleton from '../ListPageSkeleton';

const renderSkeleton = (sidebarSections: string[], sidebarFieldCount?: number) =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <ListPageSkeleton
                    list={<div aria-busy="true" aria-label="Loading projects" role="status" />}
                    sidebarFieldCount={sidebarFieldCount}
                    sidebarSections={sidebarSections}
                    title="Projects"
                />
            </MemoryRouter>
        </TooltipProvider>
    );

describe('ListPageSkeleton', () => {
    it('shows the sidebar title with a placeholder for each sidebar section', () => {
        renderSkeleton(['Categories', 'Tags']);

        expect(screen.getByText('Projects')).toBeInTheDocument();
        expect(
            within(screen.getByLabelText('Categories')).getByTestId('left-sidebar-nav-skeleton')
        ).toBeInTheDocument();
        expect(within(screen.getByLabelText('Tags')).getByTestId('left-sidebar-nav-skeleton')).toBeInTheDocument();
    });

    it('shows the header placeholder above the list placeholder the page itself shows while loading', () => {
        renderSkeleton(['Tags']);

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(within(screen.getByTestId('list-page-skeleton')).getByLabelText('Loading projects')).toBeInTheDocument();
    });

    it('marks the page as loading so its layout waits before showing the placeholders', () => {
        renderSkeleton(['Tags']);

        expect(screen.getByTestId('list-header-skeleton')).toHaveAttribute('data-list-loading', 'page');
        expect(screen.getByTestId('layout-container')).toHaveClass('has-[[data-list-loading]]:invisible');
    });

    it('stops hiding the placeholders once the delay has passed, so swapping them does not blink the page', () => {
        vi.useFakeTimers();

        try {
            renderSkeleton(['Tags']);

            act(() => {
                vi.advanceTimersByTime(SKELETON_DELAY_MS);
            });

            expect(screen.getByTestId('layout-container')).not.toHaveClass('has-[[data-list-loading]]:invisible');
            expect(screen.getByTestId('list-header-skeleton')).not.toHaveAttribute('data-list-loading');
        } finally {
            vi.useRealTimers();
        }
    });

    it('leaves the sidebar out for a page without one', () => {
        renderSkeleton([]);

        expect(screen.queryByText('Projects')).not.toBeInTheDocument();
        expect(within(screen.getByTestId('list-page-skeleton')).getByLabelText('Loading projects')).toBeInTheDocument();
    });

    it('shows field placeholders for a sidebar of filter fields', () => {
        renderSkeleton([], 3);

        expect(screen.getByText('Projects')).toBeInTheDocument();
        expect(screen.getByTestId('list-page-skeleton-fields').children).toHaveLength(3);
    });
});
