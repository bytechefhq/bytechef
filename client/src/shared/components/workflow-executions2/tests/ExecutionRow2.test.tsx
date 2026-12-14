import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import ExecutionRow2 from '@/shared/components/workflow-executions2/ExecutionRow2';
import formatExecutionDuration from '@/shared/components/workflow-executions2/formatExecutionDuration';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

const renderRow = (props: Partial<Parameters<typeof ExecutionRow2>[0]> = {}) => {
    const onSelect = vi.fn();

    render(
        <TooltipProvider>
            <ul>
                <ExecutionRow2
                    context="Sales"
                    detail="Nightly deployment"
                    duration="1.2s"
                    menu={<button type="button">Menu</button>}
                    name="Sync leads"
                    onSelect={onSelect}
                    startDate={new Date(2026, 11, 12, 17, 45, 59)}
                    status="COMPLETED"
                    version="V3"
                    {...props}
                />
            </ul>
        </TooltipProvider>
    );

    return onSelect;
};

describe('ExecutionRow2', () => {
    it('shows the execution and opens it from the name or the row', async () => {
        const onSelect = renderRow();

        expect(screen.getByText('COMPLETED')).toBeInTheDocument();
        expect(screen.getByText('Sales')).toBeInTheDocument();
        expect(screen.getByText('V3')).toBeInTheDocument();
        expect(screen.getByText('Dec 12, 5:45:59 PM')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Sync leads'}));
        await userEvent.click(screen.getByText('Nightly deployment'));

        expect(onSelect).toHaveBeenCalledTimes(2);
    });

    it('does not open the execution from the menu', async () => {
        const onSelect = renderRow();

        await userEvent.click(screen.getByRole('button', {name: 'Menu'}));

        expect(onSelect).not.toHaveBeenCalled();
    });

    it('toggles its subflows without opening the execution', async () => {
        const onToggleExpand = vi.fn();

        const onSelect = renderRow({
            children: <li>Child subflow</li>,
            expanded: true,
            onToggleExpand,
        });

        expect(screen.getByRole('list', {name: 'Subflows of Sync leads'})).toHaveTextContent('Child subflow');

        await userEvent.click(screen.getByRole('button', {name: 'Hide subflows of Sync leads'}));

        expect(onToggleExpand).toHaveBeenCalledOnce();
        expect(onSelect).not.toHaveBeenCalled();
    });

    it('has no expand button without subflows', () => {
        renderRow();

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
