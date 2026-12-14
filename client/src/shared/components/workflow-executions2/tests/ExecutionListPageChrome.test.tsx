import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import ExecutionListFooter from '@/shared/components/workflow-executions2/ExecutionListFooter';
import ExecutionListPageHeader from '@/shared/components/workflow-executions2/ExecutionListPageHeader';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

describe('ExecutionListFooter', () => {
    it('shows the results range and asks for the previous and next page', async () => {
        const handlePageChange = vi.fn();

        render(
            <ExecutionListFooter
                executionPage={{size: 20, totalElements: 60, totalPages: 3}}
                onPageChange={handlePageChange}
                pageNumber={1}
            />
        );

        const pagination = within(screen.getByTestId('list-footer')).getByRole('navigation', {name: 'Execution pages'});

        expect(pagination).toHaveTextContent('Showing 21 to 40 of 60 results');

        await userEvent.click(within(pagination).getByRole('button', {name: 'Previous'}));

        expect(handlePageChange).toHaveBeenLastCalledWith(0);

        await userEvent.click(within(pagination).getByRole('button', {name: 'Next'}));

        expect(handlePageChange).toHaveBeenLastCalledWith(2);
    });

    it('renders nothing when there are no executions to page through', () => {
        render(
            <ExecutionListFooter
                executionPage={{size: 20, totalElements: 0, totalPages: 0}}
                onPageChange={vi.fn()}
                pageNumber={0}
            />
        );

        expect(screen.queryByTestId('list-footer')).not.toBeInTheDocument();
    });
});

describe('ExecutionListPageHeader', () => {
    const renderHeader = (refreshVisible: boolean) => {
        const handleRefresh = vi.fn();

        render(
            <TooltipProvider>
                <ExecutionListPageHeader
                    fetching={false}
                    onRefresh={handleRefresh}
                    refreshVisible={refreshVisible}
                    totalElements={60}
                />
            </TooltipProvider>
        );

        return handleRefresh;
    };

    it('shows the number of executions and refreshes them', async () => {
        const handleRefresh = renderHeader(true);

        expect(screen.getByRole('heading', {name: /Executions/})).toHaveTextContent('60');

        await userEvent.click(screen.getByRole('button', {name: 'Refresh executions'}));

        expect(handleRefresh).toHaveBeenCalledTimes(1);
    });

    it('leaves out the refresh button when it is not wanted', () => {
        renderHeader(false);

        expect(screen.queryByRole('button', {name: 'Refresh executions'})).not.toBeInTheDocument();
    });
});
