import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import {DataSyncElementKind} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook, waitFor} from '@testing-library/react';
import {createElement} from 'react';
import {describe, expect, it, vi} from 'vitest';

import useDataSyncMapping, {type FieldMappingI} from '../useDataSyncMapping';

const {getOptionsMock, setElementMock, updateElementMock} = vi.hoisted(() => ({
    getOptionsMock: vi.fn(),
    setElementMock: vi.fn(),
    updateElementMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<typeof import('@/shared/middleware/graphql')>('@/shared/middleware/graphql');

    return {
        ...actual,
        useSetDataSyncElementMutation: () => ({isPending: false, mutate: setElementMock}),
        useUpdateDataSyncElementMutation: () => ({
            isPending: false,
            mutate: updateElementMock,
            mutateAsync: (...args: unknown[]) => Promise.resolve(updateElementMock(...args)),
        }),
    };
});

vi.mock('@/shared/middleware/platform/configuration', () => ({
    WorkflowNodeOptionApi: class {
        getClusterElementNodeOptions = getOptionsMock;
    },
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 1}),
}));

const wrapper = ({children}: {children: React.ReactNode}) =>
    createElement(QueryClientProvider, {client: new QueryClient()}, children);

const source = {
    componentName: 'csvFile',
    componentVersion: 1,
    id: '1',
    kind: DataSyncElementKind.Source,
    operationName: 'read',
};
const destination = {
    componentName: 'pg',
    componentVersion: 1,
    id: '2',
    kind: DataSyncElementKind.Destination,
    operationName: 'insert',
};
const processor = {
    componentName: 'dataStreamProcessor',
    componentVersion: 1,
    id: '3',
    kind: DataSyncElementKind.Processor,
    operationName: 'fieldMapper',
    parameters: {mappings: [{destinationField: 'email_address', sourceField: 'email'}]},
};

describe('useDataSyncMapping', () => {
    it('creates the field-mapper row once both sides exist and it is missing', () => {
        renderHook(
            () =>
                useDataSyncMapping({
                    dataSync: {draftWorkflowId: 'wf', elements: [source, destination], id: '10'} as never,
                }),
            {wrapper}
        );

        expect(setElementMock).toHaveBeenCalledTimes(1);
        expect(setElementMock).toHaveBeenCalledWith(
            {
                input: {
                    componentName: 'dataStreamProcessor',
                    componentVersion: 1,
                    connectionId: null,
                    dataSyncId: '10',
                    kind: DataSyncElementKind.Processor,
                    operationName: 'fieldMapper',
                    parameters: {mappings: []},
                },
            },
            {onError: expect.any(Function)}
        );
    });

    it('does not repeat a failed create on its own, only on retry', () => {
        setElementMock.mockReset();
        setElementMock.mockImplementation((_input: unknown, options?: {onError?: () => void}) => {
            options?.onError?.();
        });

        const {rerender, result} = renderHook(
            () =>
                useDataSyncMapping({
                    dataSync: {draftWorkflowId: 'wf', elements: [source, destination], id: '10'} as never,
                }),
            {wrapper}
        );

        rerender();
        rerender();

        expect(setElementMock).toHaveBeenCalledTimes(1);
        expect(result.current.processorCreationFailed).toBe(true);

        act(() => result.current.createProcessor());

        expect(setElementMock).toHaveBeenCalledTimes(2);
    });

    it('creates the field-mapper row again when it is deleted outside the step', () => {
        getOptionsMock.mockResolvedValue([]);
        setElementMock.mockReset();

        const queryClient = new QueryClient();

        const {rerender} = renderHook(
            ({elements}: {elements: unknown[]}) =>
                useDataSyncMapping({dataSync: {draftWorkflowId: 'wf', elements, id: '10'} as never}),
            {
                initialProps: {elements: [source, destination] as unknown[]},
                wrapper: ({children}: {children: React.ReactNode}) =>
                    createElement(QueryClientProvider, {client: queryClient}, children),
            }
        );

        expect(setElementMock).toHaveBeenCalledTimes(1);

        rerender({elements: [source, destination, processor]});

        expect(setElementMock).toHaveBeenCalledTimes(1);

        rerender({elements: [source, destination]});

        expect(setElementMock).toHaveBeenCalledTimes(2);
    });

    it('loads the fields again when the source changes outside the step', async () => {
        getOptionsMock.mockReset();
        getOptionsMock.mockResolvedValue([{label: 'full_name', value: 'full_name'}]);

        const queryClient = new QueryClient();

        const {rerender, result} = renderHook(
            ({table}: {table: string}) =>
                useDataSyncMapping({
                    dataSync: {
                        draftWorkflowId: 'wf',
                        elements: [{...source, parameters: {table}}, destination, processor],
                        id: '10',
                    } as never,
                }),
            {
                initialProps: {table: 'contacts'},
                wrapper: ({children}: {children: React.ReactNode}) =>
                    createElement(QueryClientProvider, {client: queryClient}, children),
            }
        );

        await waitFor(() => expect(result.current.sourceOptions).toEqual([{label: 'full_name', value: 'full_name'}]));

        getOptionsMock.mockResolvedValue([{label: 'lead_name', value: 'lead_name'}]);

        rerender({table: 'leads'});

        await waitFor(() => expect(result.current.sourceOptions).toEqual([{label: 'lead_name', value: 'lead_name'}]));
    });

    it('drops the mappings of a replaced processor', () => {
        getOptionsMock.mockResolvedValue([]);

        const mappedProcessor = {
            ...processor,
            parameters: {mappings: [{destinationField: 'email', sourceField: 'email'}]},
        };

        const {rerender, result} = renderHook(
            ({currentProcessor}: {currentProcessor: typeof processor}) =>
                useDataSyncMapping({
                    dataSync: {
                        draftWorkflowId: 'wf',
                        elements: [source, destination, currentProcessor],
                        id: '10',
                    } as never,
                }),
            {initialProps: {currentProcessor: mappedProcessor as typeof processor}, wrapper}
        );

        expect(result.current.mappings).toHaveLength(1);

        rerender({currentProcessor: {...processor, id: '4', parameters: {mappings: []}} as typeof processor});

        expect(result.current.mappings).toEqual([]);
    });

    it('keeps the default value of a mapping when another row changes', async () => {
        getOptionsMock.mockResolvedValue([]);
        updateElementMock.mockClear();

        const processorWithDefault = {
            ...processor,
            parameters: {mappings: [{defaultValue: 'US', destinationField: 'country', sourceField: 'country'}]},
        };

        const {result} = renderHook(
            () =>
                useDataSyncMapping({
                    dataSync: {
                        draftWorkflowId: 'wf',
                        elements: [source, destination, processorWithDefault],
                        id: '10',
                    } as never,
                }),
            {wrapper}
        );

        act(() => result.current.handleAddMapping());
        act(() => result.current.handleMappingChange(1, {destinationField: 'name', sourceField: 'name'}));

        await waitFor(
            () => {
                expect(updateElementMock).toHaveBeenCalledWith({
                    input: {
                        connectionId: null,
                        id: '3',
                        parameters: {
                            mappings: [
                                {defaultValue: 'US', destinationField: 'country', sourceField: 'country'},
                                {destinationField: 'name', sourceField: 'name'},
                            ],
                        },
                    },
                });
            },
            {interval: 20, timeout: 3000}
        );
    });

    it('keeps the default value of a pair that auto-map finds again', async () => {
        getOptionsMock.mockResolvedValue([{value: 'country'}, {value: 'name'}]);

        const processorWithDefault = {
            ...processor,
            parameters: {mappings: [{defaultValue: 'US', destinationField: 'country', sourceField: 'country'}]},
        };

        const {result} = renderHook(
            () =>
                useDataSyncMapping({
                    dataSync: {
                        draftWorkflowId: 'wf',
                        elements: [source, destination, processorWithDefault],
                        id: '10',
                    } as never,
                }),
            {wrapper}
        );

        await waitFor(() => expect(result.current.sourceOptions).toHaveLength(2));

        await act(async () => {
            await result.current.handleAutoMap();
        });

        expect(result.current.mappings).toEqual([
            {defaultValue: 'US', destinationField: 'country', sourceField: 'country'},
            {destinationField: 'name', sourceField: 'name'},
        ]);
    });

    it('auto-maps fields present on both sides and saves them', async () => {
        getOptionsMock.mockImplementation(({propertyName}: {propertyName: string}) =>
            Promise.resolve(
                propertyName.endsWith('sourceField')
                    ? [{value: 'email'}, {value: 'name'}, {value: 'phone'}]
                    : [{value: 'email'}, {value: 'name'}, {value: 'city'}]
            )
        );

        const {result} = renderHook(
            () =>
                useDataSyncMapping({
                    dataSync: {draftWorkflowId: 'wf', elements: [source, destination, processor], id: '10'} as never,
                }),
            {wrapper}
        );

        await waitFor(() => expect(result.current.sourceOptions).toHaveLength(3));

        await act(async () => {
            await result.current.handleAutoMap();
        });

        expect(result.current.mappings).toEqual([
            {destinationField: 'email', sourceField: 'email'},
            {destinationField: 'name', sourceField: 'name'},
        ]);

        await waitFor(
            () => {
                expect(updateElementMock).toHaveBeenCalledWith({
                    input: {
                        connectionId: null,
                        id: '3',
                        parameters: {
                            mappings: [
                                {destinationField: 'email', sourceField: 'email'},
                                {destinationField: 'name', sourceField: 'name'},
                            ],
                        },
                    },
                });
            },
            {interval: 20, timeout: 3000}
        );
    });

    describe('when the stored mapping changes outside the step', () => {
        const emailMapping = {destinationField: 'email_address', sourceField: 'email'};
        const nameMapping = {defaultValue: 'Unknown', destinationField: 'full_name', sourceField: 'name'};

        const renderStoredMapping = (initialMappings: FieldMappingI[]) => {
            getOptionsMock.mockResolvedValue([]);
            updateElementMock.mockReset();

            useDataSyncSaveStateStore.getState().clearDataSyncSaveTargets();

            const queryClient = new QueryClient();

            const {rerender, result} = renderHook(
                ({storedMappings}: {storedMappings: FieldMappingI[]}) =>
                    useDataSyncMapping({
                        dataSync: {
                            draftWorkflowId: 'wf',
                            elements: [source, destination, {...processor, parameters: {mappings: storedMappings}}],
                            id: '10',
                        } as never,
                    }),
                {
                    initialProps: {storedMappings: initialMappings},
                    wrapper: ({children}: {children: React.ReactNode}) =>
                        createElement(QueryClientProvider, {client: queryClient}, children),
                }
            );

            return {changeStoredMappings: (storedMappings: FieldMappingI[]) => rerender({storedMappings}), result};
        };

        it('shows the new rows and does not save them again', async () => {
            const {changeStoredMappings, result} = renderStoredMapping([emailMapping]);

            changeStoredMappings([emailMapping, nameMapping]);

            expect(result.current.mappings).toEqual([emailMapping, nameMapping]);

            await act(() => new Promise((resolve) => setTimeout(resolve, 700)));

            expect(updateElementMock).not.toHaveBeenCalled();
        });

        it('saves the next edit on top of the new rows', async () => {
            const {changeStoredMappings, result} = renderStoredMapping([emailMapping]);

            changeStoredMappings([emailMapping, nameMapping]);

            act(() => result.current.handleMappingChange(0, {destinationField: 'email'}));

            await waitFor(
                () =>
                    expect(updateElementMock).toHaveBeenLastCalledWith({
                        input: {
                            connectionId: null,
                            id: '3',
                            parameters: {
                                mappings: [{destinationField: 'email', sourceField: 'email'}, nameMapping],
                            },
                        },
                    }),
                {timeout: 3000}
            );
        });

        it('keeps an edit that is not saved yet', () => {
            const {changeStoredMappings, result} = renderStoredMapping([emailMapping]);

            act(() => result.current.handleMappingChange(0, {destinationField: 'email'}));

            changeStoredMappings([nameMapping]);

            expect(result.current.mappings).toEqual([{destinationField: 'email', sourceField: 'email'}]);
        });

        it('keeps a row that is not complete yet below the new rows', () => {
            const {changeStoredMappings, result} = renderStoredMapping([emailMapping]);

            act(() => result.current.handleAddMapping());
            act(() => result.current.handleMappingChange(1, {sourceField: 'phone'}));

            changeStoredMappings([emailMapping, nameMapping]);

            expect(result.current.mappings).toEqual([
                emailMapping,
                nameMapping,
                {destinationField: '', sourceField: 'phone'},
            ]);
        });

        it('keeps an incomplete row after its own save', async () => {
            const {changeStoredMappings, result} = renderStoredMapping([emailMapping]);

            act(() => result.current.handleAddMapping());
            act(() => result.current.handleMappingChange(0, {destinationField: 'email'}));

            await waitFor(() => expect(updateElementMock).toHaveBeenCalled(), {timeout: 3000});

            changeStoredMappings([{destinationField: 'email', sourceField: 'email'}]);

            expect(result.current.mappings).toEqual([
                {destinationField: 'email', sourceField: 'email'},
                {destinationField: '', sourceField: ''},
            ]);
        });

        it('ignores an older stored mapping while its own save is running', async () => {
            const {changeStoredMappings, result} = renderStoredMapping([emailMapping]);

            updateElementMock.mockImplementation(() => new Promise(() => {}));

            act(() => result.current.handleRemoveMapping(0));

            await waitFor(() => expect(updateElementMock).toHaveBeenCalled(), {timeout: 3000});

            changeStoredMappings([]);
            changeStoredMappings([emailMapping]);

            expect(result.current.mappings).toEqual([]);
        });
    });
});
