import {AppDataTableOperation, AppKind, AppServerSetValueType, ColumnType} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {
    AppNeedsType,
    EMPTY_APP_NEEDS,
    describeAppNeed,
    diffAppNeeds,
    getAllowedNeedGroups,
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
    links: [],
    operations: [AppDataTableOperation.Read, AppDataTableOperation.Create],
    ownerColumn: 'owner_id',
    serverSetValues: [{column: 'created_at', type: AppServerSetValueType.Now, value: null}],
    tableName: 'requests',
    writableColumns: ['title'],
};

const customerLink = {
    column: 'customer',
    columns: [{name: 'name', type: ColumnType.String}],
    labelColumn: 'name',
    tableName: 'customers',
};

const linkedTableNeed = {
    ...tableNeed,
    columns: [...tableNeed.columns, {name: 'customer', type: ColumnType.Link}],
    links: [customerLink],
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

describe('getAllowedNeedGroups', () => {
    it('lets a standalone app need everything, and an app ByteChef runs workflows, data tables and agents', () => {
        expect(getAllowedNeedGroups(AppKind.Standalone)).toEqual([
            'workflows',
            'tables',
            'connections',
            'apiCollections',
            'agents',
        ]);
        expect(getAllowedNeedGroups(AppKind.Bytechef)).toEqual(['workflows', 'tables', 'agents']);
    });
});

describe('needs of agents', () => {
    const agentNeed = {key: 'support', label: 'Support agent', projectUuid: 'project-4', workflowUuid: 'agent-41'};

    const workflowLabel = ({label, projectUuid}: {label?: string | null; projectUuid: string}) =>
        `${projectUuid} / ${label}`;

    it('accepts an agent in each kind of app', () => {
        expect(validateAppNeeds(AppKind.Bytechef, needsWith({agents: [agentNeed]}))).toEqual([]);
        expect(validateAppNeeds(AppKind.Standalone, needsWith({agents: [agentNeed]}))).toEqual([]);
    });

    it('refuses an agent that is not chosen, and keys that collide', () => {
        expect(validateAppNeeds(AppKind.Bytechef, needsWith({agents: [{...agentNeed, workflowUuid: ''}]}))).toEqual([
            "'support' needs an agent.",
        ]);
        expect(
            validateAppNeeds(
                AppKind.Bytechef,
                needsWith({
                    agents: [
                        {...agentNeed, key: 'first-line'},
                        {...agentNeed, key: 'first_line'},
                    ],
                })
            )
        ).toEqual(["Agent keys 'first-line' and 'first_line' collide: both normalize to 'FIRST_LINE'."]);
    });

    it('sends no label', () => {
        expect(toAppNeedsInput(needsWith({agents: [agentNeed]})).agents).toEqual([
            {key: 'support', projectUuid: 'project-4', workflowUuid: 'agent-41'},
        ]);
    });

    it('tells an added, a removed and a changed agent apart, and a new label is no change', () => {
        const otherAgent = {...agentNeed, label: 'Sales agent', workflowUuid: 'agent-42'};

        expect(diffAppNeeds(null, needsWith({agents: [agentNeed]}), {workflowLabel})).toEqual([
            {after: ['project-4 / Support agent'], change: 'added', group: 'agents', key: 'support'},
        ]);
        expect(diffAppNeeds(needsWith({agents: [agentNeed]}), EMPTY_APP_NEEDS, {workflowLabel})).toEqual([
            {before: ['project-4 / Support agent'], change: 'removed', group: 'agents', key: 'support'},
        ]);
        expect(
            diffAppNeeds(needsWith({agents: [agentNeed]}), needsWith({agents: [otherAgent]}), {workflowLabel})
        ).toEqual([
            {
                after: ['project-4 / Sales agent'],
                before: ['project-4 / Support agent'],
                change: 'changed',
                changedFields: ['agent'],
                group: 'agents',
                key: 'support',
            },
        ]);
        expect(
            diffAppNeeds(needsWith({agents: [agentNeed]}), needsWith({agents: [{...agentNeed, label: 'Renamed'}]}))
        ).toEqual([]);
    });
});

describe('validateAppNeeds', () => {
    it('accepts valid needs of each kind of app', () => {
        expect(validateAppNeeds(AppKind.Bytechef, needsWith({tables: [tableNeed]}))).toEqual([]);
        expect(
            validateAppNeeds(AppKind.Standalone, needsWith({connections: [connectionNeed], tables: [linkedTableNeed]}))
        ).toEqual([]);
    });

    it('checks the tables of a standalone app like those of an app ByteChef runs', () => {
        const needs = needsWith({
            tables: [
                {...linkedTableNeed, links: [], operations: [], ownerColumn: 'nobody', writableColumns: ['missing']},
            ],
        });

        const errors = validateAppNeeds(AppKind.Standalone, needs);

        expect(errors).toHaveLength(4);
        expect(errors).toEqual(validateAppNeeds(AppKind.Bytechef, needs));
    });

    it('refuses connections and API collections for an app ByteChef runs', () => {
        expect(validateAppNeeds(AppKind.Bytechef, needsWith({connections: [connectionNeed]}))).toEqual([
            'An app ByteChef runs cannot need connections or API collections.',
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

    it('refuses built-in columns, an owner column that is written, and a missing operation', () => {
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
                ],
            })
        );

        expect(errors).toContain("Column 'id' is a built-in column.");
        expect(errors).toContain("'requests' needs at least one operation.");
        expect(errors).toContain("The owner column 'owner_id' cannot be writable.");
    });

    it('accepts a link column with an entry in links, read-only or writable', () => {
        expect(validateAppNeeds(AppKind.Bytechef, needsWith({tables: [linkedTableNeed]}))).toEqual([]);
        expect(
            validateAppNeeds(
                AppKind.Bytechef,
                needsWith({tables: [{...linkedTableNeed, writableColumns: ['customer']}]})
            )
        ).toEqual([]);
    });

    it.each([AppKind.Bytechef, AppKind.Standalone])('accepts a file column, read-only or writable (%s)', (kind) => {
        const fileNeed = {...tableNeed, columns: [...tableNeed.columns, {name: 'photo', type: ColumnType.File}]};

        expect(validateAppNeeds(kind, needsWith({tables: [fileNeed]}))).toEqual([]);
        expect(
            validateAppNeeds(
                kind,
                needsWith({tables: [{...fileNeed, writableColumns: [...fileNeed.writableColumns, 'photo']}]})
            )
        ).toEqual([]);
    });

    it.each([
        ['no entry', {links: []}, "The link column 'customer' of data table 'requests' needs an entry in links."],
        [
            'an entry for a column that is no link',
            {links: [customerLink, {...customerLink, column: 'title'}]},
            "Column 'title' has an entry in links, but is not a listed link column of data table 'requests'.",
        ],
        [
            'two entries for one column',
            {links: [customerLink, {...customerLink, column: 'Customer'}]},
            "The link column 'Customer' has more than one entry in links.",
        ],
        [
            'a link to its own table',
            {links: [{...customerLink, tableName: 'Requests'}]},
            "The link column 'customer' links to its own data table 'requests'.",
        ],
        [
            'a link without a table',
            {links: [{...customerLink, tableName: ' '}]},
            "The link column 'customer' needs a data table.",
        ],
        [
            'no linked column',
            {links: [{...customerLink, columns: [], labelColumn: ''}]},
            "The link column 'customer' lists no column of data table 'customers'.",
        ],
        [
            'a linked built-in column',
            {links: [{...customerLink, columns: [...customerLink.columns, {name: 'id', type: ColumnType.Number}]}]},
            "Column 'id' is a built-in column.",
        ],
        [
            'a linked column that is a link',
            {links: [{...customerLink, columns: [...customerLink.columns, {name: 'region', type: ColumnType.Link}]}]},
            "The link column 'customer' lists 'region', which is a link column itself.",
        ],
        [
            'a linked column that holds files',
            {links: [{...customerLink, columns: [...customerLink.columns, {name: 'photo', type: ColumnType.File}]}]},
            "The link column 'customer' lists 'photo', which is a file column. An app cannot show files of a linked table.",
        ],
        [
            'a label that is no listed text column',
            {
                links: [
                    {
                        ...customerLink,
                        columns: [...customerLink.columns, {name: 'size', type: ColumnType.Integer}],
                        labelColumn: 'size',
                    },
                ],
            },
            "The label column 'size' of the link column 'customer' must be one of its listed text columns.",
        ],
        [
            'a link column as the owner column',
            {ownerColumn: 'customer'},
            "The owner column 'customer' of 'requests' cannot be a link column.",
        ],
        [
            'a file column as the owner column',
            {columns: [...linkedTableNeed.columns, {name: 'photo', type: ColumnType.File}], ownerColumn: 'photo'},
            "The owner column 'photo' of 'requests' cannot be a file column.",
        ],
        [
            'a constant in a file column',
            {
                columns: [...linkedTableNeed.columns, {name: 'photo', type: ColumnType.File}],
                serverSetValues: [{column: 'photo', type: AppServerSetValueType.Constant, value: 5}],
            },
            "Column 'photo' of type FILE cannot hold the server-set value CONSTANT in 'requests'.",
        ],
        [
            'a constant in a link column',
            {serverSetValues: [{column: 'customer', type: AppServerSetValueType.Constant, value: 5}]},
            "Column 'customer' of type LINK cannot hold the server-set value CONSTANT in 'requests'.",
        ],
    ])('refuses %s', (_case, overrides, error) => {
        expect(validateAppNeeds(AppKind.Bytechef, needsWith({tables: [{...linkedTableNeed, ...overrides}]}))).toEqual([
            error,
        ]);
    });

    it.each([false, true])(
        'refuses a link to a table of which a need shows only own rows (reversed: %s)',
        (reversed) => {
            const tables = [linkedTableNeed, {...tableNeed, key: 'mine', tableName: 'Customers'}];

            expect(
                validateAppNeeds(AppKind.Bytechef, needsWith({tables: reversed ? tables.toReversed() : tables}))
            ).toEqual([
                "The link column 'customer' of data table 'requests' links to a table of which 'mine' shows only own rows.",
            ]);
        }
    );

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
            {after: ['p1 / w1'], change: 'added', group: 'workflows', key: 'approve'},
            expect.objectContaining({
                after: expect.arrayContaining([expect.stringContaining('DELETE')]),
                change: 'changed',
                key: 'requests',
            }),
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

    it('shows a table that differs only by one linked column, and what its links open', () => {
        const changedLink = {
            ...customerLink,
            columns: [...customerLink.columns, {name: 'city', type: ColumnType.String}],
        };

        expect(
            diffAppNeeds(
                needsWith({tables: [linkedTableNeed]}),
                needsWith({tables: [{...linkedTableNeed, links: [changedLink]}]})
            )
        ).toEqual([
            {
                after: expect.arrayContaining(['link customer: customers (name (STRING), city (STRING)), label: name']),
                before: expect.arrayContaining(['link customer: customers (name (STRING)), label: name']),
                change: 'changed',
                changedFields: ['linked columns'],
                group: 'tables',
                key: 'requests',
                linkTexts: [
                    {
                        text: "With each row, the app also shows name and city of its entry in 'customers' (column 'customer').",
                        warning: false,
                    },
                ],
            },
        ]);
    });

    it('says what the links of an added table open, and nothing of a removed one', () => {
        const [added] = diffAppNeeds(null, needsWith({tables: [linkedTableNeed]}));
        const [removed] = diffAppNeeds(needsWith({tables: [linkedTableNeed]}), EMPTY_APP_NEEDS);

        expect(added.linkTexts).toHaveLength(1);
        expect(removed.linkTexts).toBeUndefined();
    });

    it('says who reaches the rows of an added or changed table of a standalone app only', () => {
        const openTableNeed = {...linkedTableNeed, ownerColumn: null, writableColumns: ['customer']};

        const options = {isStandalone: true};

        const [added] = diffAppNeeds(null, needsWith({tables: [openTableNeed]}), options);
        const [changed] = diffAppNeeds(
            needsWith({tables: [linkedTableNeed]}),
            needsWith({tables: [openTableNeed]}),
            options
        );
        const [removed] = diffAppNeeds(needsWith({tables: [openTableNeed]}), EMPTY_APP_NEEDS, options);
        const [addedToByteChefApp] = diffAppNeeds(null, needsWith({tables: [openTableNeed]}));

        const visitorTexts = [{text: 'Whoever the app lets in can see and add these rows.', warning: true}];

        expect(added.visitorTexts).toEqual(visitorTexts);
        expect(changed.visitorTexts).toEqual(visitorTexts);
        expect(removed.visitorTexts).toBeUndefined();
        expect(addedToByteChefApp.visitorTexts).toBeUndefined();

        expect(added.linkTexts?.[1].text).toMatch(/^Whoever the app lets in can search and see every entry/);
        expect(addedToByteChefApp.linkTexts?.[1].text).toMatch(/^Everyone who can use the app can search and see/);
    });

    it('says who can open and add the files of a table, for each kind of app', () => {
        const fileTableNeed = {
            ...tableNeed,
            columns: [{name: 'photo', type: ColumnType.File}],
            ownerColumn: null,
            serverSetValues: [],
            writableColumns: ['photo'],
        };

        const addFilesText = {
            text: "People can add a file to 'photo'. Files are not checked for viruses.",
            warning: true,
        };

        const [addedToByteChefApp] = diffAppNeeds(null, needsWith({tables: [fileTableNeed]}));
        const [addedToStandaloneApp] = diffAppNeeds(null, needsWith({tables: [fileTableNeed]}), {isStandalone: true});

        expect(addedToByteChefApp.visitorTexts).toEqual([
            {text: 'Everyone who can see a row can also open its file.', warning: true},
            addFilesText,
        ]);
        expect(addedToStandaloneApp.visitorTexts).toEqual([
            {text: 'Whoever the app lets in can see and add these rows.', warning: true},
            {text: 'Whoever the app lets in can open these files.', warning: true},
            addFilesText,
        ]);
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
        ).toEqual(['Billing / Approve invoice']);
    });

    it('names the column types and the value of a constant server-set value', () => {
        const description = describeAppNeed('tables', {
            ...tableNeed,
            serverSetValues: [{column: 'title', type: AppServerSetValueType.Constant, value: 'draft'}],
        });

        expect(description[0]).toBe('table requests');
        expect(description).toContain('columns: owner_id (NUMBER), title (STRING), created_at (DATE_TIME)');
        expect(description).toContain('set by the server: title (CONSTANT: "draft")');
    });

    it('does not split a name that has a semicolon', () => {
        expect(
            describeAppNeed('apiCollections', {endpoints: ['GET /a; b'], key: 'orders', name: 'Orders; all'})
        ).toEqual(['collection Orders; all', 'endpoints: GET /a; b']);
    });
});

describe('toAppNeedsInput', () => {
    it('drops the proxy methods of a connection whose proxy is off', () => {
        const input = toAppNeedsInput(
            needsWith({connections: [{...connectionNeed, proxyAllowedMethods: ['GET'], proxyEnabled: false}]})
        );

        expect(input.connections[0].proxyAllowedMethods).toEqual([]);
    });

    it('sends the links of a table without the type names of GraphQL', () => {
        const [table] = toAppNeedsInput(
            needsWith({tables: [{...linkedTableNeed, links: [{...customerLink, __typename: 'Link'} as never]}]})
        ).tables;

        expect(table.links).toEqual([customerLink]);
    });
});
