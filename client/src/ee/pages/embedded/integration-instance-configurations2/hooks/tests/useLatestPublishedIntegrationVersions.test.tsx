import {IntegrationInstanceConfiguration, IntegrationStatus} from '@/ee/shared/middleware/embedded/configuration';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {renderHook, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {useLatestPublishedIntegrationVersions} from '../useLatestPublishedIntegrationVersions';

const hoisted = vi.hoisted(() => ({
    getIntegrationVersionsMock: vi.fn(),
}));

vi.mock('@/ee/shared/middleware/embedded/configuration', async (importOriginal) => {
    const original = await importOriginal<typeof import('@/ee/shared/middleware/embedded/configuration')>();

    return {
        ...original,
        IntegrationApi: class {
            getIntegrationVersions = hoisted.getIntegrationVersionsMock;
        },
    };
});

const createWrapper = () => {
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

    const Wrapper = ({children}: {children: ReactNode}) => (
        <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    );

    return Wrapper;
};

describe('useLatestPublishedIntegrationVersions', () => {
    beforeEach(() => {
        hoisted.getIntegrationVersionsMock.mockReset();
    });

    it('should map each integration to its highest published version', async () => {
        hoisted.getIntegrationVersionsMock.mockImplementation(({id}: {id: number}) =>
            Promise.resolve(
                id === 1
                    ? [
                          {status: IntegrationStatus.Published, version: 1},
                          {status: IntegrationStatus.Published, version: 3},
                          {status: IntegrationStatus.Draft, version: 4},
                      ]
                    : [{status: IntegrationStatus.Draft, version: 1}]
            )
        );

        const configurations = [
            {integrationId: 1},
            {integrationId: 1},
            {integrationId: 2},
            {integrationId: undefined},
        ] as IntegrationInstanceConfiguration[];

        const {result} = renderHook(() => useLatestPublishedIntegrationVersions(configurations), {
            wrapper: createWrapper(),
        });

        await waitFor(() => {
            expect(result.current.get(1)).toBe(3);
        });

        expect(result.current.has(2)).toBe(false);
        expect(hoisted.getIntegrationVersionsMock).toHaveBeenCalledTimes(2);
    });

    it('should return an empty map without configurations', () => {
        const {result} = renderHook(() => useLatestPublishedIntegrationVersions(undefined), {
            wrapper: createWrapper(),
        });

        expect(result.current.size).toBe(0);
        expect(hoisted.getIntegrationVersionsMock).not.toHaveBeenCalled();
    });
});
