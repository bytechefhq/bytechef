import ListActiveFilterBadges from '@/shared/components/list2/ListActiveFilterBadges';
import ListPagination from '@/shared/components/list2/ListPagination';
import ListStatusChips from '@/shared/components/list2/ListStatusChips';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

describe('ListPagination', () => {
    it('shows the page and disables Previous on the first page', async () => {
        const onNextPage = vi.fn();

        render(
            <ListPagination label="Pages" onNextPage={onNextPage} onPreviousPage={vi.fn()} page={0} totalPages={3} />
        );

        expect(screen.getByRole('navigation', {name: 'Pages'})).toHaveTextContent('Page 1 of 3');
        expect(screen.getByRole('button', {name: /Previous/})).toBeDisabled();

        await userEvent.click(screen.getByRole('button', {name: /Next/}));

        expect(onNextPage).toHaveBeenCalledOnce();
    });

    it('disables Next on the last page', () => {
        render(<ListPagination label="Pages" onNextPage={vi.fn()} onPreviousPage={vi.fn()} page={2} totalPages={3} />);

        expect(screen.getByRole('button', {name: /Next/})).toBeDisabled();
    });
});

describe('ListStatusChips', () => {
    const options = [{label: 'All'}, {label: 'Failed', value: 'FAILED'}];

    it('marks the selected status and reports a new one', async () => {
        const onChange = vi.fn();

        render(<ListStatusChips label="Status" onChange={onChange} options={options} value="FAILED" />);

        expect(screen.getByRole('button', {name: 'Failed'})).toHaveAttribute('aria-pressed', 'true');
        expect(screen.getByRole('button', {name: 'All'})).toHaveAttribute('aria-pressed', 'false');

        await userEvent.click(screen.getByRole('button', {name: 'All'}));

        expect(onChange).toHaveBeenCalledWith(undefined);
    });

    it('selects All when no status is set', () => {
        render(<ListStatusChips label="Status" onChange={vi.fn()} options={options} />);

        expect(screen.getByRole('button', {name: 'All'})).toHaveAttribute('aria-pressed', 'true');
    });
});

describe('ListActiveFilterBadges', () => {
    it('renders nothing without filters', () => {
        const {container} = render(<ListActiveFilterBadges filters={[]} onResetFilters={vi.fn()} />);

        expect(container).toBeEmptyDOMElement();
    });

    it('clears one filter and offers Clear all only for several', async () => {
        const onClear = vi.fn();
        const onResetFilters = vi.fn();

        const {rerender} = render(
            <ListActiveFilterBadges
                filters={[{id: 'project', label: 'Project: Sales', onClear}]}
                onResetFilters={onResetFilters}
            />
        );

        expect(screen.queryByRole('button', {name: 'Clear all'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Clear filter Project: Sales'}));

        expect(onClear).toHaveBeenCalledOnce();

        rerender(
            <ListActiveFilterBadges
                filters={[
                    {id: 'project', label: 'Project: Sales', onClear},
                    {id: 'workflow', label: 'Workflow: Sync', onClear},
                ]}
                onResetFilters={onResetFilters}
            />
        );

        await userEvent.click(screen.getByRole('button', {name: 'Clear all'}));

        expect(onResetFilters).toHaveBeenCalledOnce();
    });
});
