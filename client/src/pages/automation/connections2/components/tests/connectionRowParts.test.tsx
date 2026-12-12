import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, renderHook, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import {type ConnectionWorkflowUsageI} from '../../utils/connectionWorkflows';
import {
    ConnectionFixLine,
    ConnectionReconnectedLine,
    ConnectionStatusLabel,
    useHasBeenOpen,
} from '../connectionRowParts';

vi.mock('../LazyConnectionDialog', () => ({
    preloadConnectionDialog: vi.fn(),
}));

const createWorkflowUsage = (workflowName: string, workflowKey = workflowName): ConnectionWorkflowUsageI => ({
    id: workflowName,
    parentName: 'Project',
    usage: 'DEPLOYMENT',
    workflowKey,
    workflowName,
});

describe('ConnectionStatusLabel', () => {
    it('should show invalid credentials', () => {
        render(<ConnectionStatusLabel health={{credentialsInvalid: true, inUse: true}} />);

        expect(screen.getByText('Credentials invalid')).toBeInTheDocument();
    });

    it('should show a connection in use', () => {
        render(
            <TooltipProvider>
                <ConnectionStatusLabel health={{credentialsInvalid: false, inUse: true}} />
            </TooltipProvider>
        );

        expect(screen.getByText('In use')).toBeInTheDocument();
    });

    it('should show an unused connection', () => {
        render(
            <TooltipProvider>
                <ConnectionStatusLabel health={{credentialsInvalid: false, inUse: false}} />
            </TooltipProvider>
        );

        expect(screen.getByText('Unused')).toBeInTheDocument();
    });
});

describe('ConnectionFixLine', () => {
    it('should offer delete and reconnect for an unused connection', async () => {
        const onDeleteClick = vi.fn();
        const onReconnectClick = vi.fn();

        render(
            <ConnectionFixLine
                canReconnect
                inUse={false}
                listShown={false}
                onDeleteClick={onDeleteClick}
                onReconnectClick={onReconnectClick}
            />
        );

        expect(screen.getByText(/no workflow uses this connection/)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Delete'}));
        await userEvent.click(screen.getByRole('button', {name: 'Reconnect'}));

        expect(onDeleteClick).toHaveBeenCalledTimes(1);
        expect(onReconnectClick).toHaveBeenCalledTimes(1);
    });

    it('should name the one failing workflow shown below', () => {
        render(
            <ConnectionFixLine
                canReconnect
                failingWorkflows={[createWorkflowUsage('Sync')]}
                inUse
                listShown
                onReconnectClick={vi.fn()}
            />
        );

        expect(screen.getByText(/The workflow below fail until it is reconnected/)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Delete'})).not.toBeInTheDocument();
    });

    it('should count several failing workflows', () => {
        render(
            <ConnectionFixLine
                canReconnect
                failingWorkflows={[createWorkflowUsage('Sync'), createWorkflowUsage('Import')]}
                inUse
                listShown={false}
                onReconnectClick={vi.fn()}
            />
        );

        expect(screen.getByText(/The 2 workflows fail until it is reconnected/)).toBeInTheDocument();
    });

    it('should explain who can reconnect when the user cannot', () => {
        render(<ConnectionFixLine canReconnect={false} inUse listShown={false} onReconnectClick={vi.fn()} />);

        expect(screen.getByText(/Workflows that use this connection fail until it is reconnected/)).toBeInTheDocument();
        expect(screen.getByText(/Only the person who created it, or an admin, can reconnect it/)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Reconnect'})).not.toBeInTheDocument();
    });
});

describe('ConnectionReconnectedLine', () => {
    it('should say that no workflow uses an unused connection', () => {
        render(<ConnectionReconnectedLine inUse={false} />);

        expect(screen.getByRole('status')).toHaveTextContent('Reconnected. No workflow uses it yet.');
    });

    it('should speak of workflows in general when their list is not loaded', () => {
        render(<ConnectionReconnectedLine inUse />);

        expect(screen.getByRole('status')).toHaveTextContent('Reconnected. Workflows that use it can run again.');
    });

    it('should name the only workflow', () => {
        render(<ConnectionReconnectedLine connectionWorkflows={[createWorkflowUsage('Sync')]} inUse />);

        expect(screen.getByRole('status')).toHaveTextContent('Reconnected. “Sync” can run again.');
    });

    it('should count one other workflow', () => {
        render(
            <ConnectionReconnectedLine
                connectionWorkflows={[createWorkflowUsage('Sync'), createWorkflowUsage('Import')]}
                inUse
            />
        );

        expect(screen.getByRole('status')).toHaveTextContent('Reconnected. “Sync” and 1 more workflow can run again.');
    });

    it('should count several other workflows', () => {
        render(
            <ConnectionReconnectedLine
                connectionWorkflows={[
                    createWorkflowUsage('Sync'),
                    createWorkflowUsage('Import'),
                    createWorkflowUsage('Export'),
                ]}
                inUse
            />
        );

        expect(screen.getByRole('status')).toHaveTextContent('Reconnected. “Sync” and 2 more workflows can run again.');
    });
});

describe('useHasBeenOpen', () => {
    it('should stay true after the first open', () => {
        const {rerender, result} = renderHook(({open}) => useHasBeenOpen(open), {initialProps: {open: false}});

        expect(result.current).toBe(false);

        rerender({open: true});

        expect(result.current).toBe(true);

        rerender({open: false});

        expect(result.current).toBe(true);
    });
});
