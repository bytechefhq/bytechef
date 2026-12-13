import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Connection} from '@/shared/middleware/automation/configuration';
import {render, screen} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import ConnectionRow from '../ConnectionRow';

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useConnectionWorkflowsQuery: () => ({data: undefined, isLoading: false}),
    useDisconnectConnectionFromWorkflowMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('@/shared/mutations/automation/connections.mutations', () => ({
    useDeleteConnectionMutation: () => ({isPending: false, mutate: vi.fn()}),
    useDisconnectConnectionMutation: () => ({isPending: false, mutate: vi.fn()}),
    useUpdateConnectionCredentialsMutation: () => ({isPending: false, mutate: vi.fn()}),
    useUpdateConnectionMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    ConnectionKeys: {connectionTags: ['connectionTags'], connections: ['connections']},
    useGetConnectionTagsQuery: () => ({data: []}),
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => true}));

vi.mock('../ConnectionRowTags', () => ({default: () => null}));

vi.mock('../ConnectionUsageList', () => ({default: () => null, getUsageLabel: () => ''}));

vi.mock('../LazyConnectionDialog', () => ({default: () => null, preloadConnectionDialog: () => undefined}));

vi.mock('../ConnectionRowFrame', () => ({
    ConnectionCreatedDateCell: () => null,
    ConnectionRowComponentIcon: () => null,
    default: ({arrived, children, open}: {arrived?: boolean; children: ReactNode; open: boolean}) => (
        <div data-arrived={String(!!arrived)} data-open={String(open)} data-testid="connection-row">
            {children}
        </div>
    ),
}));

const connection = (active: boolean): Connection =>
    ({
        active,
        componentName: 'slack',
        connectionVersion: 1,
        credentialStatus: 'VALID',
        id: 7,
        name: 'Slack account',
        tags: [],
    }) as unknown as Connection;

const renderRow = (props: {active: boolean; arrived?: boolean; onOpenChange?: () => void}) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <TooltipProvider>
                <ConnectionRow
                    arrived={props.arrived}
                    componentDefinitions={[]}
                    connection={connection(props.active)}
                    getOpenChoice={() => undefined}
                    onOpenChange={props.onOpenChange ?? vi.fn()}
                    onOpenWorkflow={vi.fn()}
                    openByDefault={false}
                />
            </TooltipProvider>
        </QueryClientProvider>
    );

describe('ConnectionRow', () => {
    it('opens an arrived connection that workflows use and remembers the choice', () => {
        const onOpenChange = vi.fn();

        renderRow({active: true, arrived: true, onOpenChange});

        const row = screen.getByTestId('connection-row');

        expect(row).toHaveAttribute('data-arrived', 'true');
        expect(row).toHaveAttribute('data-open', 'true');
        expect(onOpenChange).toHaveBeenCalledWith(7, true);
    });

    it('leaves an arrived connection closed when no workflow uses it', () => {
        const onOpenChange = vi.fn();

        renderRow({active: false, arrived: true, onOpenChange});

        expect(screen.getByTestId('connection-row')).toHaveAttribute('data-open', 'false');
        expect(onOpenChange).not.toHaveBeenCalled();
    });

    it('stays closed when the connection did not arrive', () => {
        renderRow({active: true});

        const row = screen.getByTestId('connection-row');

        expect(row).toHaveAttribute('data-arrived', 'false');
        expect(row).toHaveAttribute('data-open', 'false');
    });
});
