import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import DataTableView from '../DataTableView';
import {extractDataTableData} from '../extractDataTableData';

describe('extractDataTableData', () => {
    it('reads the rows and the optional name', () => {
        expect(extractDataTableData({name: 'leads', rows: [{rowId: 1, values: {name: 'Ada'}}]})).toEqual({
            name: 'leads',
            rows: [{rowId: 1, values: {name: 'Ada'}}],
        });
        expect(extractDataTableData({rows: []})).toEqual({name: undefined, rows: []});
    });

    it('drops rows that are not objects and defaults missing values', () => {
        expect(extractDataTableData({rows: [{rowId: 3}, 'nope', null]})).toEqual({
            name: undefined,
            rows: [{rowId: 3, values: {}}],
        });
    });

    it('rejects content without rows', () => {
        expect(extractDataTableData(undefined)).toBeUndefined();
        expect(extractDataTableData({rows: 'nope'})).toBeUndefined();
        expect(extractDataTableData([{id: 1}])).toBeUndefined();
    });
});

describe('DataTableView', () => {
    it('renders a column per value key across all rows and stringifies objects', () => {
        render(
            <DataTableView
                data={{
                    name: 'leads',
                    rows: [
                        {rowId: 1, values: {id: 1, name: 'Ada'}},
                        {rowId: 2, values: {address: {city: 'London'}, id: 2}},
                    ],
                }}
            />
        );

        expect(screen.getByText('leads')).toBeInTheDocument();
        expect(screen.getAllByRole('columnheader').map((header) => header.textContent)).toEqual([
            'id',
            'name',
            'address',
        ]);
        expect(screen.queryByText('rowId')).not.toBeInTheDocument();
        expect(screen.queryByText('values')).not.toBeInTheDocument();
        expect(screen.getByText('Ada')).toBeInTheDocument();
        expect(screen.getByText('{"city":"London"}')).toBeInTheDocument();
    });

    it('shows an empty state without rows', () => {
        render(<DataTableView data={{rows: []}} />);

        expect(screen.getByText('No rows to display.')).toBeInTheDocument();
        expect(screen.queryByRole('table')).not.toBeInTheDocument();
    });
});
