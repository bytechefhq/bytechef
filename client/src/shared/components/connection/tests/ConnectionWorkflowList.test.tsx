import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ConnectionWorkflowList, {type ConnectionWorkflowI} from '../ConnectionWorkflowList';

const connectionWorkflows: ConnectionWorkflowI[] = [
    {
        id: '1',
        parentName: 'Sales Ops',
        usage: 'DEPLOYMENT',
        version: 2,
        workflowName: 'Sync leads from the CRM into the warehouse every night',
    },
];

const renderList = (workflows: ConnectionWorkflowI[] = connectionWorkflows) =>
    render(
        <TooltipProvider>
            <ConnectionWorkflowList connectionWorkflows={workflows} isLoading={false} />
        </TooltipProvider>
    );

const mockTextWidths = (scrollWidth: number, clientWidth: number) => {
    vi.spyOn(HTMLElement.prototype, 'scrollWidth', 'get').mockReturnValue(scrollWidth);
    vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(clientWidth);
};

describe('ConnectionWorkflowList', () => {
    beforeEach(() => {
        windowResizeObserver();
    });

    afterEach(() => {
        vi.restoreAllMocks();

        resetAll();
    });

    it('shows the full workflow name on hover when it is cut off', async () => {
        mockTextWidths(400, 120);

        renderList();

        await userEvent.hover(screen.getByText('Sync leads from the CRM into the warehouse every night'));

        expect(await screen.findByRole('tooltip')).toHaveTextContent(
            'Sync leads from the CRM into the warehouse every night'
        );
    });

    it('shows no tooltip on hover when the name fits', async () => {
        mockTextWidths(120, 120);

        renderList();

        await userEvent.hover(screen.getByText('Sync leads from the CRM into the warehouse every night'));

        expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();
    });

    it('opens the workflow when its name is clicked', async () => {
        const onOpenClick = vi.fn();

        renderList([{...connectionWorkflows[0], onOpenClick}]);

        await userEvent.click(
            screen.getByRole('button', {name: 'Sync leads from the CRM into the warehouse every night'})
        );

        expect(onOpenClick).toHaveBeenCalledTimes(1);
        expect(screen.getAllByRole('button')).toHaveLength(1);
    });

    it('shows the name as plain text when the workflow cannot be opened', () => {
        renderList();

        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });
});
