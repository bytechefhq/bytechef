import useDataSyncElementStep from '@/pages/automation/data-syncs/hooks/useDataSyncElementStep';
import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import resetDataSyncQueries from '@/pages/automation/data-syncs/utils/resetDataSyncQueries';
import savePendingDataSyncChanges from '@/pages/automation/data-syncs/utils/savePendingDataSyncChanges';
import {discardPendingSaves} from '@/shared/hooks/useDebouncedSave';
import {DataSync, DataSyncElementKind, UpdateDataSyncElementDocument} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDataSync from '../ProjectDataSync';

const {saveMock, serverState} = vi.hoisted(() => ({
    saveMock: vi.fn(),
    serverState: {delimiter: ','},
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => vi.fn(),
    useParams: () => ({dataSyncId: '10', projectId: '7'}),
}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (document: unknown, variables: unknown) => () => {
        if (document === UpdateDataSyncElementDocument) {
            return saveMock(variables);
        }

        return new Promise((resolve) =>
            setTimeout(
                () =>
                    resolve({
                        clusterElementDefinition: {properties: []},
                        dataSync: {
                            elements: [
                                {
                                    componentName: 'csvFile',
                                    componentVersion: 1,
                                    connectionId: null,
                                    id: '5',
                                    kind: 'SOURCE',
                                    operationName: 'read',
                                    parameters: {delimiter: serverState.delimiter},
                                },
                            ],
                            id: '10',
                            projectId: '7',
                            title: 'CRM to DB',
                        },
                    }),
                50
            )
        );
    },
}));

vi.mock('@/pages/automation/project/components/projects-sidebar/ProjectsLeftSidebar', () => ({default: () => null}));
vi.mock('@/pages/automation/data-syncs/components/detail/DataSyncDetailHeader', () => ({default: () => null}));
vi.mock('@/pages/automation/project/components/project-header/components/ProjectItemSelect', () => ({
    default: () => null,
}));
vi.mock('@/shared/queries/automation/projects.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/automation/projects.queries')>()),
    useGetProjectQuery: () => ({data: undefined}),
}));
vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectWorkflowsQuery: () => ({data: []}),
}));
vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: []}),
}));
vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: () => ({data: undefined}),
}));
vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: []}),
}));
vi.mock('@/shared/queries/platform/useFormDisplayConditions', () => ({
    default: () => ({displayConditions: undefined, isEvaluating: false}),
}));

vi.mock('@/pages/automation/data-syncs/components/wizard/DataSyncWizard', () => ({
    default: function Wizard({dataSync}: {dataSync: DataSync}) {
        const {form} = useDataSyncElementStep({dataSync, kind: DataSyncElementKind.Source});

        return (
            <input
                aria-label="Delimiter"
                onChange={(event) => form.setValue('parameters', {delimiter: event.target.value})}
                value={String(form.watch('parameters').delimiter ?? '')}
            />
        );
    },
}));

const renderPage = async () => {
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

    render(
        <QueryClientProvider client={queryClient}>
            <MemoryRouter>
                <ProjectDataSync />
            </MemoryRouter>
        </QueryClientProvider>
    );

    await waitFor(() => expect(screen.getByLabelText('Delimiter')).toHaveValue(','));

    return queryClient;
};

const editDelimiter = (value: string) => fireEvent.change(screen.getByLabelText('Delimiter'), {target: {value}});

describe('ProjectDataSync pending edits', () => {
    beforeEach(() => {
        saveMock.mockReset().mockResolvedValue({updateDataSyncElement: true});
        serverState.delimiter = ',';

        useDataSyncSaveStateStore.getState().clearDataSyncSaveTargets();
    });

    it('shows the pulled settings after the queries are reset', async () => {
        const queryClient = await renderPage();

        serverState.delimiter = '|';

        act(() => resetDataSyncQueries(queryClient));

        await waitFor(() => expect(screen.getByLabelText('Delimiter')).toHaveValue('|'));

        expect(saveMock).not.toHaveBeenCalled();
    });

    it('does not send a discarded edit over the pulled settings', async () => {
        const queryClient = await renderPage();

        editDelimiter(';');

        serverState.delimiter = '|';

        act(() => {
            discardPendingSaves();
            resetDataSyncQueries(queryClient);
        });

        await waitFor(() => expect(screen.getByLabelText('Delimiter')).toHaveValue('|'));

        expect(saveMock).not.toHaveBeenCalled();
    });

    it('sends a pending edit at once and waits for the server to store it', async () => {
        let finishSaving: (value: unknown) => void = () => {};

        saveMock.mockReturnValue(
            new Promise((resolve) => {
                finishSaving = resolve;
            })
        );

        const queryClient = await renderPage();

        editDelimiter(';');

        const onSaved = vi.fn();

        let saving: Promise<void> = Promise.resolve();

        act(() => {
            saving = savePendingDataSyncChanges(queryClient, '10').then(onSaved);
        });

        await waitFor(() =>
            expect(saveMock).toHaveBeenCalledWith({
                input: {connectionId: null, id: '5', parameters: {delimiter: ';'}},
            })
        );

        expect(onSaved).not.toHaveBeenCalled();

        await act(async () => {
            finishSaving({updateDataSyncElement: true});

            await saving;
        });

        expect(onSaved).toHaveBeenCalledWith(true);
    });

    it('sends a newer edit only after the older save has finished', async () => {
        let finishFirstSave: (value: unknown) => void = () => {};

        saveMock.mockReturnValueOnce(
            new Promise((resolve) => {
                finishFirstSave = resolve;
            })
        );

        const queryClient = await renderPage();

        editDelimiter(';');

        act(() => {
            void savePendingDataSyncChanges(queryClient, '10');
        });

        await waitFor(() => expect(saveMock).toHaveBeenCalledTimes(1));

        editDelimiter('|');

        let saving: Promise<boolean> = Promise.resolve(false);

        act(() => {
            saving = savePendingDataSyncChanges(queryClient, '10');
        });

        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 0));
        });

        expect(saveMock).toHaveBeenCalledTimes(1);

        await act(async () => {
            finishFirstSave({updateDataSyncElement: true});
        });

        await waitFor(() => expect(saveMock).toHaveBeenCalledTimes(2));

        expect(saveMock).toHaveBeenLastCalledWith({
            input: {connectionId: null, id: '5', parameters: {delimiter: '|'}},
        });

        await act(async () => {
            await expect(saving).resolves.toBe(true);
        });
    });

    it('sends an edit the server refused again before saving changes', async () => {
        saveMock.mockRejectedValueOnce(new Error('refused'));

        const queryClient = await renderPage();

        editDelimiter(';');

        await waitFor(() => expect(saveMock).toHaveBeenCalledTimes(1));

        await waitFor(() => expect(queryClient.getMutationCache().findAll({status: 'pending'})).toHaveLength(0));

        let saved: boolean | undefined;

        await act(async () => {
            saved = await savePendingDataSyncChanges(queryClient, '10');
        });

        expect(saved).toBe(true);
        expect(saveMock).toHaveBeenCalledTimes(2);
        expect(saveMock).toHaveBeenLastCalledWith({
            input: {connectionId: null, id: '5', parameters: {delimiter: ';'}},
        });
    });

    it('reports a pending edit the server refused', async () => {
        saveMock.mockRejectedValue(new Error('refused'));

        const queryClient = await renderPage();

        editDelimiter(';');

        let saved: boolean | undefined;

        await act(async () => {
            saved = await savePendingDataSyncChanges(queryClient, '10');
        });

        expect(saved).toBe(false);
    });

    it('resolves at once when nothing is pending', async () => {
        const queryClient = await renderPage();

        await expect(savePendingDataSyncChanges(queryClient, '10')).resolves.toBe(true);

        expect(saveMock).not.toHaveBeenCalled();
    });
});
