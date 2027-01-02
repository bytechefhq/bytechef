import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {renderHook, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useAppNeedListScopes from '../useAppNeedListScopes';

const hoisted = vi.hoisted(() => ({request: vi.fn()}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (_document: unknown, variables: unknown) => () => hoisted.request(variables),
}));

const renderScopes = () => {
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

    const wrapper = ({children}: {children: ReactNode}) => (
        <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    );

    return renderHook(() => useAppNeedListScopes({environmentId: '2', workspaceId: '7'}), {wrapper});
};

describe('useAppNeedListScopes', () => {
    beforeEach(() => {
        hoisted.request.mockReset();
    });

    it('says that it is loading, then what the person may list and edit', async () => {
        hoisted.request.mockResolvedValue({myWorkspaceScopes: ['DATA_TABLE_VIEW', 'WORKFLOW_VIEW']});

        const {result} = renderScopes();

        expect(result.current).toMatchObject({failed: false, loading: true, tables: false});

        await waitFor(() => expect(result.current.loading).toBe(false));

        expect(result.current).toEqual({
            apiCollections: false,
            connections: false,
            editTables: false,
            failed: false,
            loading: false,
            projectDeployments: false,
            projects: true,
            tables: true,
        });
        expect(hoisted.request).toHaveBeenCalledExactlyOnceWith({environment: 'PRODUCTION', workspaceId: '7'});
    });

    it('says that the rights could not be loaded', async () => {
        hoisted.request.mockRejectedValue(new Error('unavailable'));

        const {result} = renderScopes();

        await waitFor(() => expect(result.current.failed).toBe(true));

        expect(result.current).toMatchObject({loading: false, tables: false});
    });
});
