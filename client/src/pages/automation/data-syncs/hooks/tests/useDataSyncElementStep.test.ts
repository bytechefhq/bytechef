import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import {DataSyncElementKind} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook, waitFor} from '@testing-library/react';
import {createElement} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useDataSyncElementStep from '../useDataSyncElementStep';

const {fetcherMock, setElementMock, updateElementMock} = vi.hoisted(() => ({
    fetcherMock: vi.fn(),
    setElementMock: vi.fn(),
    updateElementMock: vi.fn(),
}));

const READ_OPERATION = {name: 'read', title: 'Read', type: 'SOURCE'};
const READ_ALL_OPERATION = {name: 'readAll', title: 'Read all', type: 'SOURCE'};

const operationsState = vi.hoisted(() => ({value: [] as {name: string; title: string; type: string}[]}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<typeof import('@/shared/middleware/graphql')>('@/shared/middleware/graphql');

    return {
        ...actual,
        useClusterElementDefinitionQuery: () => ({
            data: {
                clusterElementDefinition: {
                    properties: [
                        {name: 'path', type: 'STRING'},
                        {defaultValue: 'UTF-8', name: 'encoding', type: 'STRING'},
                    ],
                },
            },
        }),
        useSetDataSyncElementMutation: () => ({
            isPending: false,
            mutateAsync: (...args: unknown[]) => Promise.resolve(setElementMock(...args)),
        }),
        useUpdateDataSyncElementMutation: () => ({
            isPending: false,
            mutate: updateElementMock,
            mutateAsync: (...args: unknown[]) => Promise.resolve(updateElementMock(...args)),
        }),
    };
});

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: fetcherMock,
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({
        data: [
            {clusterElementsCount: {SOURCE: 1}, name: 'csvFile', title: 'CSV File', version: 1},
            {clusterElementsCount: {DESTINATION: 1}, name: 'postgresql', title: 'PostgreSQL', version: 1},
        ],
    }),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: () => ({
        data: {clusterElements: operationsState.value, connection: undefined},
    }),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/platform/useFormDisplayConditions', () => ({
    default: () => ({displayConditions: undefined, isEvaluating: false}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

const wrapper = ({children}: {children: React.ReactNode}) =>
    createElement(QueryClientProvider, {client: new QueryClient()}, children);

const sourceElement = {
    componentName: 'csvFile',
    componentVersion: 1,
    connectionId: null,
    id: '5',
    kind: DataSyncElementKind.Source,
    operationName: 'read',
    parameters: {delimiter: ';'},
};

describe('useDataSyncElementStep', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        operationsState.value = [READ_OPERATION, READ_ALL_OPERATION];

        useDataSyncSaveStateStore.getState().clearDataSyncSaveTargets();
    });

    it('lists only components that offer the step kind', () => {
        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        expect(result.current.candidateDefinitions.map((definition) => definition.name)).toEqual(['csvFile']);
    });

    it('sets the element with schema defaults fetched for the operation being picked, not the stale render-time query', async () => {
        fetcherMock.mockReturnValue(() =>
            Promise.resolve({
                clusterElementDefinition: {
                    properties: [
                        {defaultValue: ',', name: 'delimiter', type: 'STRING'},
                        {name: 'path', type: 'STRING'},
                    ],
                },
            })
        );

        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.handleComponentChange('csvFile'));
        act(() => result.current.handleOperationChange('read'));

        await waitFor(() => {
            expect(setElementMock).toHaveBeenCalled();
        });

        expect(setElementMock).toHaveBeenCalledWith(
            expect.objectContaining({
                input: expect.objectContaining({
                    componentName: 'csvFile',
                    componentVersion: 1,
                    dataSyncId: '10',
                    kind: DataSyncElementKind.Source,
                    operationName: 'read',
                    parameters: {delimiter: ','},
                }),
            }),
            expect.anything()
        );
    });

    it('debounces a field edit into one whole-map update', async () => {
        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [sourceElement], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.form.setValue('parameters.path', '/tmp/a.csv'));
        act(() => result.current.form.setValue('parameters.path', '/tmp/b.csv'));

        await waitFor(
            () => {
                expect(updateElementMock).toHaveBeenCalledTimes(1);
            },
            {interval: 20, timeout: 3000}
        );

        expect(updateElementMock).toHaveBeenCalledWith({
            input: {connectionId: null, id: '5', parameters: {delimiter: ';', path: '/tmp/b.csv'}},
        });

        expect(setElementMock).not.toHaveBeenCalled();
    });

    it('saves a field changed back to its loaded value after the first edit was saved', async () => {
        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [sourceElement], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.form.setValue('parameters.delimiter', ','));

        await waitFor(() => expect(updateElementMock).toHaveBeenCalledTimes(1), {timeout: 3000});

        act(() => result.current.form.setValue('parameters.delimiter', ';'));

        await waitFor(() => expect(updateElementMock).toHaveBeenCalledTimes(2), {timeout: 3000});

        expect(updateElementMock).toHaveBeenLastCalledWith({
            input: {connectionId: null, id: '5', parameters: {delimiter: ';'}},
        });
    });

    it('saves a connection changed back to its loaded value after the first change was saved', async () => {
        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [{...sourceElement, connectionId: '1'}], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.handleConnectionChange('2'));

        await waitFor(() => expect(updateElementMock).toHaveBeenCalledTimes(1), {timeout: 3000});

        act(() => result.current.handleConnectionChange('1'));

        await waitFor(() => expect(updateElementMock).toHaveBeenCalledTimes(2), {timeout: 3000});

        expect(updateElementMock).toHaveBeenLastCalledWith({
            input: {connectionId: '1', id: '5', parameters: {delimiter: ';'}},
        });
    });

    it('puts a saved edit into the cached data sync', async () => {
        const queryClient = new QueryClient();
        const dataSync = {elements: [sourceElement], id: '10'};

        queryClient.setQueryData(['dataSync', {id: '10'}], {dataSync});

        const {result} = renderHook(
            () => useDataSyncElementStep({dataSync: dataSync as never, kind: DataSyncElementKind.Source}),
            {
                wrapper: ({children}: {children: React.ReactNode}) =>
                    createElement(QueryClientProvider, {client: queryClient}, children),
            }
        );

        act(() => result.current.form.setValue('parameters.delimiter', ','));

        await waitFor(() => expect(updateElementMock).toHaveBeenCalledTimes(1), {timeout: 3000});

        expect(queryClient.getQueryData(['dataSync', {id: '10'}])).toEqual({
            dataSync: {...dataSync, elements: [{...sourceElement, parameters: {delimiter: ','}}]},
        });
    });

    it('ignores the schema of an operation that is no longer picked', async () => {
        let finishFirstSchema: (value: unknown) => void = () => {};

        const definition = {clusterElementDefinition: {properties: [{name: 'path', type: 'STRING'}]}};

        fetcherMock.mockImplementation(
            (_document: unknown, variables: {clusterElementName: string}) => () =>
                variables.clusterElementName === 'read'
                    ? new Promise((resolve) => {
                          finishFirstSchema = resolve;
                      })
                    : Promise.resolve(definition)
        );

        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.handleComponentChange('csvFile'));
        act(() => result.current.handleOperationChange('read'));
        act(() => result.current.handleOperationChange('readAll'));

        await waitFor(() => expect(setElementMock).toHaveBeenCalledTimes(1));

        await act(async () => {
            finishFirstSchema(definition);
        });

        expect(setElementMock).toHaveBeenCalledTimes(1);
        expect(setElementMock.mock.calls[0][0].input.operationName).toBe('readAll');
        expect(result.current.selectedOperationName).toBe('readAll');
    });

    it('restores the previous operation when the server refuses the new one', async () => {
        fetcherMock.mockReturnValue(() =>
            Promise.resolve({clusterElementDefinition: {properties: [{name: 'path', type: 'STRING'}]}})
        );
        setElementMock.mockImplementationOnce((_variables, options: {onError: () => void}) => {
            options.onError();

            return Promise.reject(new Error('refused'));
        });

        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [sourceElement], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.handleOperationChange('readAll'));

        await waitFor(() => expect(setElementMock).toHaveBeenCalled());

        await waitFor(() => expect(result.current.selectedOperationName).toBe('read'));
    });

    it('forgets refused saves of the replaced operation and of the mapping it drops', async () => {
        fetcherMock.mockReturnValue(() => Promise.resolve({clusterElementDefinition: {properties: []}}));
        setElementMock.mockImplementationOnce((_variables, options: {onSuccess: (data: unknown) => void}) => {
            const data = {setDataSyncElement: {parameters: {}}};

            options.onSuccess(data);

            return data;
        });

        const refusedSave = vi.fn().mockRejectedValue(new Error('refused'));

        useDataSyncSaveStateStore.getState().trackDataSyncSave('10', DataSyncElementKind.Source, refusedSave);
        useDataSyncSaveStateStore.getState().trackDataSyncSave('10', 'mapping', refusedSave);

        await waitFor(() =>
            expect(
                Object.values(useDataSyncSaveStateStore.getState().targets).map((saveTarget) => saveTarget.status)
            ).toEqual(['failed', 'failed'])
        );

        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [sourceElement], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.handleOperationChange('readAll'));

        await waitFor(() => expect(useDataSyncSaveStateStore.getState().targets).toEqual({}));

        useDataSyncSaveStateStore.getState().retryFailedDataSyncSaves('10');

        expect(refusedSave).toHaveBeenCalledTimes(2);
    });

    it('sends a waiting edit before the operation that replaces it', async () => {
        fetcherMock.mockReturnValue(() => Promise.resolve({clusterElementDefinition: {properties: []}}));

        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [sourceElement], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.form.setValue('parameters', {delimiter: '|'}));
        act(() => result.current.handleOperationChange('readAll'));

        await waitFor(() => expect(setElementMock).toHaveBeenCalledTimes(1));

        expect(updateElementMock).toHaveBeenCalledTimes(1);
        expect(updateElementMock.mock.invocationCallOrder[0]).toBeLessThan(setElementMock.mock.invocationCallOrder[0]);
    });

    it('restores the previous operation when its schema cannot be loaded', async () => {
        fetcherMock.mockReturnValue(() => Promise.reject(new Error('unavailable')));

        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [sourceElement], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.handleOperationChange('readAll'));

        expect(result.current.selectedOperationName).toBe('readAll');

        await waitFor(() => expect(result.current.selectedOperationName).toBe('read'));

        expect(setElementMock).not.toHaveBeenCalled();
    });

    it('does not call either mutation when only picking a component', () => {
        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.handleComponentChange('csvFile'));

        expect(setElementMock).not.toHaveBeenCalled();
        expect(updateElementMock).not.toHaveBeenCalled();
    });

    it('picks the only operation of a component and offers no choice', async () => {
        operationsState.value = [READ_OPERATION];

        fetcherMock.mockReturnValue(() => Promise.resolve({clusterElementDefinition: {properties: []}}));
        setElementMock.mockResolvedValue({setDataSyncElement: {parameters: {}}});

        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {wrapper}
        );

        act(() => result.current.handleComponentChange('csvFile'));

        expect(result.current.selectedOperationName).toBe('read');
        expect(result.current.operationSelectVisible).toBe(false);

        await waitFor(() => expect(setElementMock).toHaveBeenCalledTimes(1));
    });

    it('offers the only operation again when picking it failed, without retrying by itself', async () => {
        operationsState.value = [READ_OPERATION];

        fetcherMock.mockReturnValue(() => Promise.reject(new Error('offline')));

        const {result} = renderHook(
            () =>
                useDataSyncElementStep({
                    dataSync: {elements: [], id: '10'} as never,
                    kind: DataSyncElementKind.Source,
                }),
            {
                wrapper: ({children}: {children: React.ReactNode}) =>
                    createElement(
                        QueryClientProvider,
                        {client: new QueryClient({defaultOptions: {queries: {retry: false}}})},
                        children
                    ),
            }
        );

        act(() => result.current.handleComponentChange('csvFile'));

        await waitFor(() => expect(result.current.operationSelectVisible).toBe(true));

        expect(result.current.selectedOperationName).toBe('');
        expect(fetcherMock).toHaveBeenCalledTimes(1);
        expect(setElementMock).not.toHaveBeenCalled();
    });

    it('clears the pickers and form when the same hook instance is reused for a kind with no element', () => {
        const dataSync = {elements: [sourceElement], id: '10'} as never;

        const {rerender, result} = renderHook(
            ({kind}: {kind: DataSyncElementKind}) => useDataSyncElementStep({dataSync, kind}),
            {initialProps: {kind: DataSyncElementKind.Source}, wrapper}
        );

        expect(result.current.selectedComponentName).toBe('csvFile');
        expect(result.current.selectedOperationName).toBe('read');
        expect(result.current.form.getValues('parameters')).toEqual({delimiter: ';'});

        rerender({kind: DataSyncElementKind.Destination});

        expect(result.current.selectedComponentName).toBe('');
        expect(result.current.selectedOperationName).toBe('');
        expect(result.current.form.getValues('connectionId')).toBeNull();
        expect(result.current.form.getValues('parameters')).toEqual({});
    });

    describe('when the stored element changes outside the step', () => {
        const renderStoredElement = (initialElement: typeof sourceElement) => {
            const queryClient = new QueryClient();

            const {rerender, result} = renderHook(
                ({element}: {element: object}) =>
                    useDataSyncElementStep({
                        dataSync: {elements: [element], id: '10'} as never,
                        kind: DataSyncElementKind.Source,
                    }),
                {
                    initialProps: {element: initialElement as object},
                    wrapper: ({children}: {children: React.ReactNode}) =>
                        createElement(QueryClientProvider, {client: queryClient}, children),
                }
            );

            return {changeStoredElement: (element: object) => rerender({element}), result};
        };

        const changedElement = {...sourceElement, connectionId: '7', parameters: {delimiter: '|', path: '/new.csv'}};

        it('shows the new values and does not save them again', async () => {
            const {changeStoredElement, result} = renderStoredElement(sourceElement);

            changeStoredElement(changedElement);

            expect(result.current.form.getValues()).toEqual({
                connectionId: '7',
                parameters: {delimiter: '|', path: '/new.csv'},
            });

            await act(() => new Promise((resolve) => setTimeout(resolve, 700)));

            expect(updateElementMock).not.toHaveBeenCalled();
        });

        it('saves the next edit on top of the new values', async () => {
            const {changeStoredElement, result} = renderStoredElement(sourceElement);

            changeStoredElement(changedElement);

            act(() => result.current.form.setValue('parameters.delimiter', ','));

            await waitFor(
                () =>
                    expect(updateElementMock).toHaveBeenLastCalledWith({
                        input: {connectionId: '7', id: '5', parameters: {delimiter: ',', path: '/new.csv'}},
                    }),
                {timeout: 3000}
            );
        });

        it('keeps an edit that is not saved yet', () => {
            const {changeStoredElement, result} = renderStoredElement(sourceElement);

            act(() => result.current.form.setValue('parameters.delimiter', ','));

            changeStoredElement(changedElement);

            expect(result.current.form.getValues('parameters')).toEqual({delimiter: ','});
        });

        it('does not take filled-in defaults for an edit', () => {
            const {changeStoredElement, result} = renderStoredElement(sourceElement);

            act(() => {
                result.current.form.setValue('parameters.encoding', 'UTF-8');
                result.current.form.setValue('parameters.path', '');
            });

            changeStoredElement(changedElement);

            expect(result.current.form.getValues('parameters')).toEqual({delimiter: '|', path: '/new.csv'});
        });

        it('keeps a component that is being picked', () => {
            const {changeStoredElement, result} = renderStoredElement(sourceElement);

            act(() => result.current.handleComponentChange('postgresql'));

            changeStoredElement(changedElement);

            expect(result.current.selectedComponentName).toBe('postgresql');
        });

        it('ignores an older stored value while its own save is running', async () => {
            const {changeStoredElement, result} = renderStoredElement(sourceElement);

            updateElementMock.mockImplementationOnce(() => new Promise(() => {}));

            act(() => result.current.form.setValue('parameters.delimiter', ','));

            await waitFor(() => expect(updateElementMock).toHaveBeenCalled(), {timeout: 3000});

            changeStoredElement({...sourceElement, parameters: {delimiter: ','}});
            changeStoredElement(sourceElement);

            expect(result.current.form.getValues('parameters')).toEqual({delimiter: ','});
        });
    });
});
