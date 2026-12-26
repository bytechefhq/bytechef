import {AppDataTableOperation, AppKind, AppServerSetValueType, ColumnType} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {
    AppNeedsType,
    EMPTY_APP_NEEDS,
    describeAppNeed,
    diffAppNeeds,
    toAppNeedsInput,
    validateAppNeeds,
} from '../appNeeds';

const tableNeed = {
    columns: [
        {name: 'owner_id', type: ColumnType.Number},
        {name: 'title', type: ColumnType.String},
        {name: 'created_at', type: ColumnType.DateTime},
    ],
    key: 'requests',
    operations: [AppDataTableOperation.Read, AppDataTableOperation.Create],
    ownerColumn: 'owner_id',
    serverSetValues: [{column: 'created_at', type: AppServerSetValueType.Now, value: null}],
    tableName: 'requests',
    writableColumns: ['title'],
};

const connectionNeed = {
    actionNames: ['sendMessage'],
    componentName: 'slack',
    connectionVersion: 1,
    key: 'slack',
    proxyAllowedMethods: [],
    proxyEnabled: false,
    toolNames: [],
};

const needsWith = (needs: Partial<AppNeedsType>): AppNeedsType => ({...EMPTY_APP_NEEDS, ...needs});

describe('validateAppNeeds', () => {
    it('accepts valid needs of each kind of app', () => {
        expect(validateAppNeeds(AppKind.Bytechef, needsWith({tables: [tableNeed]}))).toEqual([]);
        expect(validateAppNeeds(AppKind.Standalone, needsWith({connections: [connectionNeed]}))).toEqual([]);
    });

    it('refuses connections and API collections for an app ByteChef runs, and tables for a standalone app', () => {
        expect(validateAppNeeds(AppKind.Bytechef, needsWith({connections: [connectionNeed]}))).toEqual([
            'An app ByteChef runs cannot need connections or API collections.',
        ]);
        expect(validateAppNeeds(AppKind.Standalone, needsWith({tables: [tableNeed]}))).toEqual([
            'An app that runs on its own host cannot need data tables.',
        ]);
    });

    it('refuses keys that do not match the key pattern and keys that collide', () => {
        const errors = validateAppNeeds(
            AppKind.Standalone,
            needsWith({
                connections: [
                    {...connectionNeed, key: 'Slack'},
                    {...connectionNeed, key: 'support-crm'},
                    {...connectionNeed, key: 'support_crm'},
                ],
            })
        );

        expect(errors).toHaveLength(2);
        expect(errors[0]).toMatch(/key 'Slack' must start with a lowercase letter/);
        expect(errors[1]).toMatch(/'support-crm' and 'support_crm' collide/);
    });

    it('refuses link and built-in columns, an owner column that is written, and a missing operation', () => {
        const errors = validateAppNeeds(
            AppKind.Bytechef,
            needsWith({
                tables: [
                    {
                        ...tableNeed,
                        columns: [...tableNeed.columns, {name: 'id', type: ColumnType.Number}],
                        operations: [],
                        writableColumns: ['owner_id'],
                    },
                    {
                        ...tableNeed,
                        columns: [{name: 'customer', type: ColumnType.Link}],
                        key: 'linked',
                        ownerColumn: null,
                        serverSetValues: [],
                        tableName: 'linked',
                        writableColumns: [],
                    },
                ],
            })
        );

        expect(errors).toContain("Column 'id' is a built-in column.");
        expect(errors).toContain("'requests' needs at least one operation.");
        expect(errors).toContain("The owner column 'owner_id' cannot be writable.");
        expect(errors).toContain("Data table 'linked' has the link column 'customer' and cannot be used by an app.");
    });

    it('refuses a server-set value the column cannot hold', () => {
        const errors = validateAppNeeds(
            AppKind.Bytechef,
            needsWith({
                tables: [
                    {
                        ...tableNeed,
                        serverSetValues: [{column: 'title', type: AppServerSetValueType.Now, value: null}],
                        writableColumns: [],
                    },
                ],
            })
        );

        expect(errors).toEqual(["Column 'title' of type STRING cannot hold the server-set value NOW in 'requests'."]);
    });

    it('refuses a column that two needs of the same table use as owner and as written column', () => {
        const errors = validateAppNeeds(
            AppKind.Bytechef,
            needsWith({
                tables: [
                    tableNeed,
                    {
                        ...tableNeed,
                        key: 'requests-admin',
                        ownerColumn: null,
                        serverSetValues: [],
                        writableColumns: ['owner_id'],
                    },
                ],
            })
        );

        expect(errors).toEqual([
            "Column 'owner_id' is the owner column of 'requests' and cannot be written or server-set by 'requests-admin'.",
        ]);
    });

    it('refuses a connection without a component and an API collection without a name', () => {
        const errors = validateAppNeeds(
            AppKind.Standalone,
            needsWith({
                apiCollections: [{endpoints: ['GET /orders'], key: 'orders', name: ' '}],
                connections: [{...connectionNeed, componentName: ''}],
            })
        );

        expect(errors).toEqual(["Connection 'slack' needs a component.", "API collection 'orders' needs a name."]);
    });
});

describe('diffAppNeeds', () => {
    it('lists added, changed and removed needs', () => {
        const before = needsWith({
            tables: [tableNeed, {...tableNeed, key: 'old-table', tableName: 'old'}],
        });
        const after = needsWith({
            tables: [{...tableNeed, operations: [...tableNeed.operations, AppDataTableOperation.Delete]}],
            workflows: [
                {
                    inputSchema: null,
                    key: 'approve',
                    outputSchema: null,
                    projectUuid: 'p1',
                    workflowUuid: 'w1',
                },
            ],
        });

        expect(diffAppNeeds(before, after)).toEqual([
            {after: 'p1 / w1', change: 'added', group: 'workflows', key: 'approve'},
            expect.objectContaining({after: expect.stringContaining('DELETE'), change: 'changed', key: 'requests'}),
            expect.objectContaining({change: 'removed', key: 'old-table'}),
        ]);
    });

    it('lists a workflow whose input schema alone changed, and names the field', () => {
        const workflowNeed = {
            inputSchema: {properties: {amount: {type: 'number'}}, type: 'object'},
            key: 'approve',
            outputSchema: null,
            projectUuid: 'p1',
            workflowUuid: 'w1',
        };

        expect(
            diffAppNeeds(
                needsWith({workflows: [workflowNeed]}),
                needsWith({
                    workflows: [
                        {...workflowNeed, inputSchema: {properties: {amount: {type: 'string'}}, type: 'object'}},
                    ],
                })
            )
        ).toEqual([expect.objectContaining({change: 'changed', changedFields: ['input schema'], key: 'approve'})]);
    });

    it('lists changes to the project of a workflow, a column type and a constant server-set value', () => {
        const constantTableNeed = {
            ...tableNeed,
            serverSetValues: [{column: 'title', type: AppServerSetValueType.Constant, value: 'draft'}],
            writableColumns: [],
        };
        const workflowNeed = {
            inputSchema: null,
            key: 'approve',
            outputSchema: null,
            projectUuid: 'p1',
            workflowUuid: 'w1',
        };

        expect(
            diffAppNeeds(
                needsWith({tables: [constantTableNeed], workflows: [workflowNeed]}),
                needsWith({
                    tables: [
                        {
                            ...constantTableNeed,
                            columns: constantTableNeed.columns.map((column) =>
                                column.name === 'owner_id' ? {...column, type: ColumnType.String} : column
                            ),
                            serverSetValues: [{column: 'title', type: AppServerSetValueType.Constant, value: 'final'}],
                        },
                    ],
                    workflows: [{...workflowNeed, projectUuid: 'p2'}],
                })
            )
        ).toEqual([
            expect.objectContaining({changedFields: ['project'], key: 'approve'}),
            expect.objectContaining({changedFields: ['columns', 'server-set values'], key: 'requests'}),
        ]);
    });

    it('ignores the order of the keys of a schema', () => {
        const workflowNeed = {
            inputSchema: {properties: {}, type: 'object'},
            key: 'approve',
            outputSchema: null,
            projectUuid: 'p1',
            workflowUuid: 'w1',
        };

        expect(
            diffAppNeeds(
                needsWith({workflows: [workflowNeed]}),
                needsWith({
                    workflows: [
                        {
                            ...workflowNeed,
                            inputSchema: Object.fromEntries([
                                ['type', 'object'],
                                ['properties', {}],
                            ]),
                        },
                    ],
                })
            )
        ).toEqual([]);
    });

    it('treats every need as added when nothing was accepted', () => {
        expect(diffAppNeeds(null, needsWith({connections: [connectionNeed]}))).toEqual([
            expect.objectContaining({change: 'added', group: 'connections', key: 'slack'}),
        ]);
    });
});

describe('describeAppNeed', () => {
    it('names a workflow by its project and workflow', () => {
        expect(
            describeAppNeed(
                'workflows',
                {inputSchema: null, key: 'approve', outputSchema: null, projectUuid: 'p1', workflowUuid: 'w1'},
                {workflowLabel: () => 'Billing / Approve invoice'}
            )
        ).toBe('Billing / Approve invoice');
    });

    it('names the column types and the value of a constant server-set value', () => {
        const description = describeAppNeed('tables', {
            ...tableNeed,
            serverSetValues: [{column: 'title', type: AppServerSetValueType.Constant, value: 'draft'}],
        });

        expect(description).toContain('owner_id (NUMBER)');
        expect(description).toContain('title (CONSTANT: "draft")');
    });
});

describe('toAppNeedsInput', () => {
    it('drops the proxy methods of a connection whose proxy is off', () => {
        const input = toAppNeedsInput(
            needsWith({connections: [{...connectionNeed, proxyAllowedMethods: ['GET'], proxyEnabled: false}]})
        );

        expect(input.connections[0].proxyAllowedMethods).toEqual([]);
    });
});
