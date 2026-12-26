import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useDuplicateDataTableDialog from '../useDuplicateDataTableDialog';

const hoisted = vi.hoisted(() => {
    return {
        duplicateMutate: vi.fn(),
        invalidateQueries: vi.fn(),
    };
});

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/middleware/graphql')>();

    return {
        ...actual,
        useDataTablesQuery: () => ({
            data: {
                dataTables: [
                    {baseName: 'albums', columns: [{id: '1', name: 'photo', type: 'FILE'}], id: 'table-files'},
                    {baseName: 'TestTable', columns: [{id: '2', name: 'name', type: 'STRING'}], id: 'table-123'},
                ],
            },
        }),
        useDuplicateDataTableMutation: vi.fn((options: {onSuccess: () => void}) => ({
            mutate: (vars: unknown) => {
                hoisted.duplicateMutate(vars);
                options.onSuccess();
            },
        })),
    };
});

vi.mock('@/shared/queries/automation/datatables.queries', () => ({
    DataTableKeys: {
        list: (environmentId: number, workspaceId: number) => ['dataTables', environmentId, workspaceId],
    },
}));

vi.mock('@tanstack/react-query', () => ({
    useQueryClient: vi.fn(() => ({
        invalidateQueries: hoisted.invalidateQueries,
    })),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn(() => 1049),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn(() => 2),
}));

describe('useDuplicateDataTableDialog', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    describe('initial state', () => {
        it('returns open as false initially', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            expect(result.current.open).toBe(false);
        });

        it('returns empty duplicateValue initially', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            expect(result.current.duplicateValue).toBe('');
        });
    });

    describe('dialog operations', () => {
        it('opens dialog with table id and base name', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            expect(result.current.open).toBe(true);
            expect(result.current.duplicateValue).toBe('TestTable_copy');
        });

        it('closes dialog', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            act(() => {
                result.current.handleClose();
            });

            expect(result.current.open).toBe(false);
            expect(result.current.duplicateValue).toBe('');
        });

        it('updates duplicate value', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            act(() => {
                result.current.handleDuplicateValueChange('CopyName');
            });

            expect(result.current.duplicateValue).toBe('CopyName');
        });
    });

    describe('hasFileColumn', () => {
        it('looks only at the table that is copied', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            expect(result.current.hasFileColumn).toBe(false);

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            expect(result.current.hasFileColumn).toBe(false);

            act(() => {
                result.current.handleOpen('table-files', 'albums');
            });

            expect(result.current.hasFileColumn).toBe(true);
        });
    });

    describe('canDuplicate', () => {
        it('returns true when name is not empty', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            expect(result.current.canDuplicate).toBe(true);
        });

        it('returns false when name is empty', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            act(() => {
                result.current.handleDuplicateValueChange('');
            });

            expect(result.current.canDuplicate).toBe(false);
        });

        it('returns false when name is whitespace only', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            act(() => {
                result.current.handleDuplicateValueChange('   ');
            });

            expect(result.current.canDuplicate).toBe(false);
        });
    });

    describe('submit', () => {
        it('submits duplicate with correct parameters', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            act(() => {
                result.current.handleDuplicateSubmit();
            });

            expect(hoisted.duplicateMutate).toHaveBeenCalledWith({
                input: {
                    environmentId: '2',
                    newBaseName: 'TestTable_copy',
                    tableId: 'table-123',
                },
            });
        });

        it('trims the duplicate value before submitting', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            act(() => {
                result.current.handleDuplicateValueChange('  CopyName  ');
            });

            act(() => {
                result.current.handleDuplicateSubmit();
            });

            expect(hoisted.duplicateMutate).toHaveBeenCalledWith({
                input: {
                    environmentId: '2',
                    newBaseName: 'CopyName',
                    tableId: 'table-123',
                },
            });
        });

        it('closes dialog after successful submit', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            act(() => {
                result.current.handleDuplicateSubmit();
            });

            expect(result.current.open).toBe(false);
        });

        it('refreshes the data tables and the storage usage after a successful submit', () => {
            const {result} = renderHook(() => useDuplicateDataTableDialog());

            act(() => {
                result.current.handleOpen('table-123', 'TestTable');
            });

            act(() => {
                result.current.handleDuplicateSubmit();
            });

            expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['dataTables']});
            expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['DataTableStorageUsage']});
        });
    });
});
