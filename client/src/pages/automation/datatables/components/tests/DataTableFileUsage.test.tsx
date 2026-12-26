import {render, resetAll, screen, waitFor} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import DataTableFileUsage from '../DataTableFileUsage';

const fetchMock = vi.fn();

const hoisted = vi.hoisted(() => ({currentEnvironmentId: 2}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => number) =>
        selector({currentWorkspaceId: 1049}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => number) =>
        selector({currentEnvironmentId: hoisted.currentEnvironmentId}),
}));

const mockUsage = (usage: {limitBytes: number; unlimited: boolean; usedBytes: number | string}) =>
    fetchMock.mockImplementation(() =>
        Promise.resolve(Response.json({data: {dataTableFileStorageUsage: {percentage: 1, ...usage}}}))
    );

beforeEach(() => {
    hoisted.currentEnvironmentId = 2;

    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    resetAll();
    fetchMock.mockReset();
    vi.unstubAllGlobals();
});

describe('DataTableFileUsage', () => {
    it.each([
        [{limitBytes: 1_073_741_824, unlimited: false, usedBytes: 13_002_342}, 'Files: 12.4 MB of 1 GB used'],
        [{limitBytes: 0, unlimited: true, usedBytes: 13_002_342}, 'Files: 12.4 MB used'],
        [{limitBytes: 1_610_612_736, unlimited: false, usedBytes: '500'}, 'Files: 500 B of 1.5 GB used'],
        [{limitBytes: 1_073_741_824, unlimited: false, usedBytes: 1_048_575}, 'Files: 1 MB of 1 GB used'],
        [{limitBytes: 1_073_741_824, unlimited: false, usedBytes: 1_610_612_736}, 'Files: 1.5 GB of 1 GB used'],
    ])('tells the space used by files', async (usage, text) => {
        mockUsage(usage);

        render(<DataTableFileUsage />);

        expect(await screen.findByText(text)).toBeInTheDocument();

        const requestBody = JSON.parse(fetchMock.mock.calls[0][1].body);

        expect(requestBody.variables).toEqual({environmentId: '2', workspaceId: '1049'});
    });

    it('shows nothing while no file uses space', async () => {
        mockUsage({limitBytes: 1_073_741_824, unlimited: false, usedBytes: 0});

        const queryClient = new QueryClient();

        render(
            <QueryClientProvider client={queryClient}>
                <DataTableFileUsage />
            </QueryClientProvider>
        );

        await waitFor(() => expect(queryClient.isFetching()).toBe(0));

        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(screen.queryByText(/^Files:/)).not.toBeInTheDocument();
    });

    it('shows the usage of the environment after a switch', async () => {
        mockUsage({limitBytes: 0, unlimited: true, usedBytes: 2_048});

        const {rerender} = render(<DataTableFileUsage />);

        expect(await screen.findByText('Files: 2 KB used')).toBeInTheDocument();

        mockUsage({limitBytes: 0, unlimited: true, usedBytes: 3_072});

        hoisted.currentEnvironmentId = 3;

        rerender(<DataTableFileUsage />);

        expect(screen.queryByText('Files: 2 KB used')).not.toBeInTheDocument();
        expect(await screen.findByText('Files: 3 KB used')).toBeInTheDocument();

        const requestBody = JSON.parse(fetchMock.mock.calls[1][1].body);

        expect(requestBody.variables).toEqual({environmentId: '3', workspaceId: '1049'});
    });

    it('loads the usage anew whenever the page opens', async () => {
        mockUsage({limitBytes: 0, unlimited: true, usedBytes: 2_048});

        const queryClient = new QueryClient();

        const usage = (
            <QueryClientProvider client={queryClient}>
                <DataTableFileUsage />
            </QueryClientProvider>
        );

        const {unmount} = render(usage);

        expect(await screen.findByText('Files: 2 KB used')).toBeInTheDocument();

        unmount();

        mockUsage({limitBytes: 0, unlimited: true, usedBytes: 1_024});

        render(usage);

        expect(await screen.findByText('Files: 1 KB used')).toBeInTheDocument();
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });
});
