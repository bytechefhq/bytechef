import {AppNeedKind} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {describeMissingAppNeed, fromConfirmedAppNeed, toRecord} from '../appDeployedNeeds';

describe('appDeployedNeeds', () => {
    it('describes a missing need with its key in quotes', () => {
        expect(describeMissingAppNeed({key: 'stock', kind: AppNeedKind.Table})).toBe('table "stock"');
        expect(describeMissingAppNeed({key: 'orders api', kind: AppNeedKind.ApiCollection})).toBe(
            'API collection "orders api"'
        );
    });

    it('turns the stored form of a confirmed table need into the form the need descriptions read', () => {
        expect(
            fromConfirmedAppNeed(AppNeedKind.Table, {
                columns: {name: 'STRING', quantity: 'INTEGER'},
                operations: ['READ', 'UPDATE'],
                ownerColumn: null,
                serverSetValues: {updated: {type: 'NOW', value: null}},
                tableName: 'stock',
                writableColumns: ['quantity'],
            })
        ).toEqual({
            group: 'tables',
            need: {
                columns: [
                    {name: 'name', type: 'STRING'},
                    {name: 'quantity', type: 'INTEGER'},
                ],
                key: '',
                operations: ['READ', 'UPDATE'],
                ownerColumn: null,
                serverSetValues: [{column: 'updated', type: 'NOW', value: null}],
                tableName: 'stock',
                writableColumns: ['quantity'],
            },
        });
    });

    it('keeps the schemas of a confirmed workflow need as maps', () => {
        const inputSchema = {properties: {amount: {type: 'number'}}, type: 'object'};

        expect(
            fromConfirmedAppNeed(AppNeedKind.Workflow, {inputSchema, projectUuid: 'p1', workflowUuid: 'w1'}).need
        ).toEqual({inputSchema, key: '', outputSchema: null, projectUuid: 'p1', workflowUuid: 'w1'});
    });

    it('reads only plain objects as records', () => {
        expect(toRecord({name: 'stock'})).toEqual({name: 'stock'});
        expect(toRecord(['stock'])).toEqual({});
        expect(toRecord(null)).toEqual({});
    });

    it('keeps the project and workflow of a confirmed workflow need', () => {
        expect(fromConfirmedAppNeed(AppNeedKind.Workflow, {projectUuid: 'p1', workflowUuid: 'w1'})).toEqual({
            group: 'workflows',
            need: {inputSchema: null, key: '', outputSchema: null, projectUuid: 'p1', workflowUuid: 'w1'},
        });
    });
});
