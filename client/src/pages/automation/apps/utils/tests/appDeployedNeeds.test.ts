import {AppNeedKind, AppUserAuthMode} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {
    describeMissingAppNeed,
    fromConfirmedAppNeed,
    getConfirmedTableVisitors,
    getMissingNeedLinkTexts,
    getMissingNeedVisitorTexts,
    toRecord,
} from '../appDeployedNeeds';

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
                links: [],
                operations: ['READ', 'UPDATE'],
                ownerColumn: null,
                serverSetValues: [{column: 'updated', type: 'NOW', value: null}],
                tableName: 'stock',
                writableColumns: ['quantity'],
            },
        });
    });

    describe('with a link column', () => {
        const storedNeed = {
            columns: {customer: 'LINK'},
            links: {customer: {columns: {city: 'STRING', name: 'STRING'}, labelColumn: 'name', tableName: 'customers'}},
            operations: ['READ'],
            tableName: 'requests',
            writableColumns: [],
        };

        const missingNeed = {
            key: 'requests',
            kind: AppNeedKind.Table,
            label: 'table requests',
            linkColumn: null,
            need: storedNeed,
            needHash: 'hash',
        };

        const readText = {
            text: "With each row, the app also shows name and city of its entry in 'customers' (column 'customer').",
            warning: false,
        };

        it('keeps the links of the stored need', () => {
            expect(fromConfirmedAppNeed(AppNeedKind.Table, storedNeed).need).toMatchObject({
                links: [
                    {
                        column: 'customer',
                        columns: [
                            {name: 'city', type: 'STRING'},
                            {name: 'name', type: 'STRING'},
                        ],
                        labelColumn: 'name',
                        tableName: 'customers',
                    },
                ],
            });
        });

        it('says what the links of a missing need open, and first that a link moved', () => {
            expect(getMissingNeedLinkTexts(missingNeed)).toEqual([readText]);
            expect(getMissingNeedLinkTexts({...missingNeed, linkColumn: 'customer'})).toEqual([
                {
                    text: "The column 'customer' no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first.",
                    warning: true,
                },
                readText,
            ]);
            expect(getMissingNeedLinkTexts({...missingNeed, kind: AppNeedKind.Workflow, need: {}})).toEqual([]);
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

describe('getMissingNeedVisitorTexts', () => {
    const missingNeed = {
        kind: AppNeedKind.Table,
        need: {
            columns: {created_by: 'NUMBER'},
            operations: ['READ'],
            serverSetValues: {created_by: {type: 'CALLER_ID'}},
            tableName: 'requests',
        },
    };

    it('reads the stored form of a table need and warns', () => {
        expect(getMissingNeedVisitorTexts(missingNeed, {isSignInOff: true, isStandalone: true})).toEqual([
            {text: 'Whoever the app lets in can see these rows.', warning: true},
            {text: 'This table needs sign-in, which is switched off for this app.', warning: true},
        ]);
    });

    it('says nothing for another kind of need', () => {
        expect(
            getMissingNeedVisitorTexts({kind: AppNeedKind.Workflow, need: {}}, {isSignInOff: true, isStandalone: true})
        ).toEqual([]);
    });
});

describe('getConfirmedTableVisitors', () => {
    const toConfirmedNeed = (need: Record<string, unknown>) => ({
        coveredByOtherRow: false,
        fillingId: '40',
        key: 'people',
        kind: AppNeedKind.Table,
        liveNeeds: [],
        movedLinkColumns: [],
        need: {columns: {name: 'STRING', photo: 'FILE'}, operations: ['READ'], tableName: 'people', ...need},
        needHash: 'hash-people',
        usedByLiveVersion: true,
    });

    it.each([
        [
            'of an open table',
            {},
            ['Whoever the app lets in can see these rows.', 'Whoever the app lets in can open these files.'],
        ],
        ['of a table without files', {columns: {name: 'STRING'}}, ['Whoever the app lets in can see these rows.']],
        [
            'the app only adds rows to',
            {operations: ['CREATE'], writableColumns: ['photo']},
            ['Whoever the app lets in can add rows to this table.'],
        ],
        ['of a table with own rows', {ownerColumn: 'name'}, ['This table works only for people who are signed in.']],
    ])('says who can open the files %s when the sign-in changes', (_case, need, sentences) => {
        const [tableVisitors] = getConfirmedTableVisitors([toConfirmedNeed(need)], AppUserAuthMode.Optional);

        expect(tableVisitors.texts.map(({text}) => text)).toEqual(sentences);
    });
});
