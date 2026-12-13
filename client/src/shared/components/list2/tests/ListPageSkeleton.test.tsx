import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, within} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {describe, expect, it} from 'vitest';

import ListPageSkeleton from '../ListPageSkeleton';

const renderSkeleton = (sidebarSections: string[]) =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <ListPageSkeleton
                    list={<div aria-busy="true" aria-label="Loading projects" role="status" />}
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

        expect(screen.getByTestId('list-header-skeleton')).toHaveAttribute('data-list-loading');
        expect(screen.getByTestId('layout-container')).toHaveClass(
            'has-[[data-list-loading]]:animate-reveal-after-delay'
        );
    });

    it('leaves the sidebar out for a page without one', () => {
        renderSkeleton([]);

        expect(screen.queryByText('Projects')).not.toBeInTheDocument();
        expect(within(screen.getByTestId('list-page-skeleton')).getByLabelText('Loading projects')).toBeInTheDocument();
    });
});
