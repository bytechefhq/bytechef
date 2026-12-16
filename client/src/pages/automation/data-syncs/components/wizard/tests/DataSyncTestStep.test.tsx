import DataSyncTestStep from '@/pages/automation/data-syncs/components/wizard/DataSyncTestStep';
import {ResponseError} from '@/shared/middleware/platform/configuration';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {outputState, savePendingDataSyncChangesMock, saveTestOutputMock} = vi.hoisted(() => ({
    outputState: {value: undefined as object | undefined},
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
    useGetWorkflowNodeOutputQuery: () => ({data: outputState.value, isFetching: false}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 2}),
}));

describe('DataSyncTestStep', () => {
    beforeEach(() => {
        outputState.value = undefined;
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

        await user.click(screen.getByRole('button', {name: 'Run test'}));

        await waitFor(() => expect(screen.getByText('relation "orders" does not exist')).toBeInTheDocument());

        expect(saveTestOutputMock).toHaveBeenCalledWith({
            environmentId: 2,
            id: 'wf',
            workflowNodeName: 'dataStream_1',
        });
        expect(screen.getByRole('button', {name: 'Test again'})).toBeInTheDocument();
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

        await user.click(screen.getByRole('button', {name: 'Run test'}));

        await waitFor(() =>
            expect(
                screen.getByText("Your latest changes couldn't be saved, so the test didn't run.")
            ).toBeInTheDocument()
        );

        expect(saveTestOutputMock).not.toHaveBeenCalled();
    });

    it('shows the result in plain words, without the node name or the output schema', () => {
        outputState.value = {
            outputResponse: {
                outputSchema: {properties: [{name: 'status', type: 'STRING'}], type: 'OBJECT'},
                sampleOutput: {
                    endTime: '2026-12-16T07:53:27.029819',
                    recordsRead: 3,
                    recordsWritten: 3,
                    startTime: '2026-12-16T07:53:24.84772',
                    status: 'COMPLETED',
                },
            },
        };

        render(
            <QueryClientProvider client={new QueryClient()}>
                <DataSyncTestStep dataSyncId="10" draftWorkflowId="wf" />
            </QueryClientProvider>
        );

        expect(screen.getByText('Sync completed')).toBeInTheDocument();
        expect(screen.getByText('3 records copied from the source to the destination.')).toBeInTheDocument();
        expect(screen.getByText('2 s')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Test again'})).toBeInTheDocument();
        expect(screen.queryByText('dataStream_1')).not.toBeInTheDocument();
        expect(screen.queryByText('Output Schema')).not.toBeInTheDocument();
    });

    it('does not show an earlier success next to a failure', async () => {
        outputState.value = {outputResponse: {sampleOutput: {status: 'COMPLETED'}}};
        saveTestOutputMock.mockRejectedValue(new Error('failed'));

        const user = userEvent.setup();

        render(
            <QueryClientProvider client={new QueryClient()}>
                <DataSyncTestStep dataSyncId="10" draftWorkflowId="wf" />
            </QueryClientProvider>
        );

        await user.click(screen.getByRole('button', {name: 'Test again'}));

        await waitFor(() => expect(screen.getByText('Test failed')).toBeInTheDocument());

        expect(screen.queryByText('Sync completed')).not.toBeInTheDocument();
    });
});
