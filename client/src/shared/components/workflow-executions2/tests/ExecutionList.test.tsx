import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import ExecutionListColumnHeader from '@/shared/components/workflow-executions2/ExecutionListColumnHeader';
import ExecutionListRows from '@/shared/components/workflow-executions2/ExecutionListRows';
import {type ExecutionListItemI} from '@/shared/components/workflow-executions2/executionListColumns';
import formatExecutionDuration from '@/shared/components/workflow-executions2/formatExecutionDuration';
import useExecutionListTable from '@/shared/components/workflow-executions2/useExecutionListTable';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

const buildItem = (overrides: Partial<ExecutionListItemI> = {}): ExecutionListItemI => ({
    context: 'Sales',
    detail: 'Nightly deployment',
    duration: '1.2s',
    id: 'job-1',
    menu: <button type="button">Menu</button>,
    name: 'Sync leads',
    onSelect: vi.fn(),
    startDate: new Date(2026, 11, 12, 17, 45, 59),
    status: 'COMPLETED',
    version: 'V3',
    ...overrides,
});

const ExecutionListHarness = ({items}: {items: ExecutionListItemI[]}) => {
    const executionListTable = useExecutionListTable({contextLabel: 'Project', detailLabel: 'Source', items});

    return (
        <TooltipProvider>
            <ExecutionListColumnHeader table={executionListTable} />

            <ul aria-label="Executions">
                <ExecutionListRows table={executionListTable} />
            </ul>
        </TooltipProvider>
    );
};

describe('ExecutionList', () => {
    it('renders the column headers from the column definitions', () => {
        render(<ExecutionListHarness items={[buildItem()]} />);

        for (const header of ['Status', 'Workflow', 'Project', 'Source', 'Version', 'Duration', 'Started']) {
            expect(screen.getByText(header)).toBeInTheDocument();
        }
    });

    it('shows the execution and opens it from the name or the row', async () => {
        const item = buildItem();

        render(<ExecutionListHarness items={[item]} />);

        expect(screen.getByText('COMPLETED')).toBeInTheDocument();
        expect(screen.getByText('V3')).toBeInTheDocument();
        expect(screen.getByText('Dec 12, 5:45:59 PM')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Sync leads'}));
        await userEvent.click(screen.getByText('Nightly deployment'));

        expect(item.onSelect).toHaveBeenCalledTimes(2);
    });

    it('does not open the execution from the menu', async () => {
        const item = buildItem();

        render(<ExecutionListHarness items={[item]} />);

        await userEvent.click(screen.getByRole('button', {name: 'Menu'}));

        expect(item.onSelect).not.toHaveBeenCalled();
    });

    it('expands and collapses subflows without opening the execution', async () => {
        const item = buildItem({subRows: [buildItem({id: 'job-2', name: 'Child subflow'})]});

        render(<ExecutionListHarness items={[item]} />);

        expect(screen.queryByRole('list', {name: 'Subflows of Sync leads'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Show subflows of Sync leads'}));

        expect(screen.getByRole('list', {name: 'Subflows of Sync leads'})).toHaveTextContent('Child subflow');

        await userEvent.click(screen.getByRole('button', {name: 'Hide subflows of Sync leads'}));

        expect(screen.queryByRole('list', {name: 'Subflows of Sync leads'})).not.toBeInTheDocument();
        expect(item.onSelect).not.toHaveBeenCalled();
    });

    it('has no expand button without subflows', () => {
        render(<ExecutionListHarness items={[buildItem()]} />);

        expect(screen.queryByRole('button', {name: /subflows/})).not.toBeInTheDocument();
    });
});

describe('formatExecutionDuration', () => {
    const at = (milliseconds: number) => new Date(1_000_000 + milliseconds);

    it('formats milliseconds, seconds and minutes', () => {
        expect(formatExecutionDuration({endDate: at(323), startDate: at(0)})).toBe('323ms');
        expect(formatExecutionDuration({endDate: at(7_400), startDate: at(0)})).toBe('7.4s');
        expect(formatExecutionDuration({endDate: at(130_000), startDate: at(0)})).toBe('2m 10s');
    });

    it('returns nothing while running or when the dates are reversed', () => {
        expect(formatExecutionDuration({startDate: at(0)})).toBeUndefined();
        expect(formatExecutionDuration({endDate: at(0), startDate: at(10)})).toBeUndefined();
        expect(formatExecutionDuration(undefined)).toBeUndefined();
    });
});
