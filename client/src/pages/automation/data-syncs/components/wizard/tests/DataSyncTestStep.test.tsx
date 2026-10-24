import DataSyncTestStep from '@/pages/automation/data-syncs/components/wizard/DataSyncTestStep';
import {ResponseError} from '@/shared/middleware/platform/configuration';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {savePendingDataSyncChangesMock, saveTestOutputMock} = vi.hoisted(() => ({
    savePendingDataSyncChangesMock: vi.fn(),
    saveTestOutputMock: vi.fn(),
}));

vi.mock('@/pages/automation/data-syncs/utils/savePendingDataSyncChanges', () => ({
    default: savePendingDataSyncChangesMock,
}));

vi.mock('@/shared/middleware/platform/configuration', async () => ({
    ...(await vi.importActual<typeof import('@/shared/middleware/platform/configuration')>(
        '@/shared/middleware/platform/configuration'
    )),
    WorkflowNodeTestOutputApi: class {
        saveWorkflowNodeTestOutput = saveTestOutputMock;
    },
}));

vi.mock('@/shared/queries/platform/workflowNodeOutputs.queries', () => ({
    WorkflowNodeOutputKeys: {workflowNodeOutputs: ['workflowNodeOutputs']},
    useGetWorkflowNodeOutputQuery: () => ({data: undefined, isFetching: false}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 2}),
}));

describe('DataSyncTestStep', () => {
    beforeEach(() => {
        savePendingDataSyncChangesMock.mockReset().mockResolvedValue(true);
        saveTestOutputMock.mockReset();
    });

    it('runs the draft and shows why it failed', async () => {
        saveTestOutputMock.mockRejectedValue(
            new ResponseError(new Response(JSON.stringify({detail: 'relation "orders" does not exist'}), {status: 400}))
        );

        const user = userEvent.setup();

        render(
            <QueryClientProvider client={new QueryClient()}>
                <DataSyncTestStep dataSyncId="10" draftWorkflowId="wf" />
            </QueryClientProvider>
        );

        await user.click(screen.getByRole('button', {name: 'Test'}));

        await waitFor(() => expect(screen.getByText('relation "orders" does not exist')).toBeInTheDocument());

        expect(saveTestOutputMock).toHaveBeenCalledWith({
            environmentId: 2,
            id: 'wf',
            workflowNodeName: 'dataStream_1',
        });
        expect(screen.getByRole('button', {name: 'Retry'})).toBeInTheDocument();
        expect(savePendingDataSyncChangesMock).toHaveBeenCalledWith(expect.anything(), '10');
    });

    it('does not run the draft when the latest changes could not be saved', async () => {
        savePendingDataSyncChangesMock.mockResolvedValue(false);

        const user = userEvent.setup();

        render(
            <QueryClientProvider client={new QueryClient()}>
                <DataSyncTestStep dataSyncId="10" draftWorkflowId="wf" />
            </QueryClientProvider>
        );

        await user.click(screen.getByRole('button', {name: 'Test'}));

        await waitFor(() =>
            expect(
                screen.getByText("Your latest changes couldn't be saved, so the test didn't run.")
            ).toBeInTheDocument()
        );

        expect(saveTestOutputMock).not.toHaveBeenCalled();
    });
});
