import {TemplatesLayoutContainerCategoryFilters} from '@/pages/automation/templates/components/layout-container/TemplatesLayoutContainerCategoryFilters';
import {TemplatesLayoutContainerSearchBar} from '@/pages/automation/templates/components/layout-container/TemplatesLayoutContainerSearchBar';
import {render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {describe, expect, it} from 'vitest';

const LocationDisplay = () => {
    const {search} = useLocation();

    return <span data-testid="location-search">{search}</span>;
};

const renderFilters = (initialEntry = '/') =>
    render(
        <MemoryRouter initialEntries={[initialEntry]}>
            <TemplatesLayoutContainerSearchBar placeholder="Search templates" />

            <TemplatesLayoutContainerCategoryFilters />

            <LocationDisplay />
        </MemoryRouter>
    );

describe('Templates layout container filters', () => {
    it('highlights the category the URL filters by', () => {
        renderFilters('/?category=sales');

        expect(screen.getByRole('button', {name: 'Sales'})).toHaveClass('bg-surface-brand-primary');
        expect(screen.getByRole('button', {name: 'All'})).not.toHaveClass('bg-surface-brand-primary');
    });

    it('highlights All when the URL has no category', () => {
        renderFilters();

        expect(screen.getByRole('button', {name: 'All'})).toHaveClass('bg-surface-brand-primary');
    });

    it('writes the chosen category to the URL and removes it again for All', async () => {
        renderFilters();

        await userEvent.click(screen.getByRole('button', {name: 'Sales'}));

        expect(screen.getByTestId('location-search')).toHaveTextContent('?category=sales');

        await userEvent.click(screen.getByRole('button', {name: 'All'}));

        expect(screen.getByTestId('location-search')).toBeEmptyDOMElement();
    });

    it('shows the query the URL filters by in the search box', () => {
        renderFilters('/?q=slack');

        expect(screen.getByPlaceholderText('Search templates')).toHaveValue('slack');
    });

    it('writes the typed query to the URL', async () => {
        renderFilters();

        await userEvent.type(screen.getByPlaceholderText('Search templates'), 'jira');

        await waitFor(
            () => {
                expect(screen.getByTestId('location-search')).toHaveTextContent('?q=jira');
            },
            {interval: 5, timeout: 5000}
        );
    });
});
