import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {ChartOptionsI} from '../chartDescription';
import type {ChartDescriptionType, SummaryFunctionType, SummaryQueryI, SummaryUnitType} from '../protocol';
import type {SummaryOptionsI} from '../summaries';

type DrawnDescriptionType = Extract<ChartDescriptionType, {categories: string[]}>;
type GroupsType = Record<string, unknown>[];

const MONTH = {column: 'created', unit: 'MONTH' as const};
const STATUS = {column: 'status'};
const TOTAL = [{key: 'total', label: 'Total'}];

const NOT_ALL_GROUPS = 'Not all groups are shown';
const NOTHING = 'Nothing to show yet';
const TOO_MANY_POINTS = 'This chart has too many points to show';
const TOO_MANY_SERIES = 'This chart has too many series to show';

describe('createChartDescription', () => {
    let chartDescription: typeof import('../chartDescription');
    let summaries: typeof import('../summaries');

    const createQuery = (query: Partial<SummaryQueryI> = {}, functionName: SummaryFunctionType = 'COUNT') => ({
        groupBy: [MONTH],
        measures: [{function: functionName, name: 'total'}],
        ...query,
    });

    const remember = (groups: GroupsType, query: SummaryQueryI, isTruncated = false) => {
        summaries.rememberSummary(groups, query, isTruncated);

        return {error: null as Error | null, groups, isLoading: false};
    };

    const describeChart = (options: Partial<ChartOptionsI>) =>
        chartDescription.createChartDescription(
            {series: TOTAL, title: 'Requests', type: 'bar', x: 'created', ...options},
            'en'
        );

    const draw = (options: Partial<ChartOptionsI>) => {
        const description = describeChart(options);

        expect(description).toHaveProperty('categories');

        return description as DrawnDescriptionType;
    };

    const getValues = ({series}: DrawnDescriptionType) =>
        Object.fromEntries(series.map(({label, values}) => [label, values]));

    const expectMistake = (options: Partial<ChartOptionsI>, message: string) => {
        let mistake: unknown;

        try {
            describeChart(options);
        } catch (error) {
            mistake = error;
        }

        expect(mistake).toBeInstanceOf(chartDescription.ChartMistakeError);
        expect((mistake as Error).message).toContain(message);
    };

    beforeEach(async () => {
        vi.resetModules();

        chartDescription = await import('../chartDescription');
        summaries = await import('../summaries');
    });

    describe('days in UTC', () => {
        const UTC_DAYS = 'Days are in UTC, not in your time zone';

        const rememberUtcDays = (groups: GroupsType, query: SummaryQueryI) => {
            summaries.rememberSummary(groups, query, false, [], true);

            return {error: null, groups, isLoading: false};
        };

        it.each(['bar', 'line', 'pie'] as const)('are named below a %s chart', (type) => {
            const summary = rememberUtcDays([{created: '2026-12-01', total: 3}], createQuery());

            expect(draw({summary, type}).note).toBe(UTC_DAYS);
        });

        it('are named when the chart is split by a date', () => {
            const groups = [{created: '2026-12-01', status: 'open', total: 3}];
            const summary = rememberUtcDays(groups, createQuery({groupBy: [STATUS, MONTH]}));

            expect(draw({splitBy: 'created', summary, x: 'status'}).note).toBe(UTC_DAYS);
        });

        it('are not named without a date or in the time zone of the browser', () => {
            const query = createQuery({groupBy: [STATUS]});

            expect(
                draw({summary: rememberUtcDays([{status: 'open', total: 3}], query), x: 'status'})
            ).not.toHaveProperty('note');
            expect(draw({summary: remember([{created: '2026-12-01', total: 3}], createQuery())})).not.toHaveProperty(
                'note'
            );
        });
    });

    describe('periods of a summary', () => {
        it.each<[SummaryUnitType | undefined, string[], string[]]>([
            ['MONTH', ['2026-10-01', '2026-12-01'], ['Oct 2026', 'Nov 2026', 'Dec 2026']],
            ['DAY', ['2024-02-28', '2024-03-01'], ['Feb 28, 2024', 'Feb 29, 2024', 'Mar 1, 2024']],
            [
                'WEEK',
                ['2025-12-22', '2026-01-05'],
                ['Week of Dec 22, 2025', 'Week of Dec 29, 2025', 'Week of Jan 5, 2026'],
            ],
            ['QUARTER', ['2025-10-01', '2026-04-01'], ['Q4 2025', 'Q1 2026', 'Q2 2026']],
            ['YEAR', ['2024-01-01', '2026-01-01'], ['2024', '2025', '2026']],
            [undefined, ['2026-11-30', '2026-12-02'], ['Nov 30, 2026', 'Dec 1, 2026', 'Dec 2, 2026']],
        ])('fills a missing one by %s', (unit, [first, last], categories) => {
            const groups = [
                {created: first, total: 2},
                {created: last, total: 1},
            ];
            const groupBy = [{column: 'created', unit}];

            const expectValues = (functionName: SummaryFunctionType, values: (number | null)[]) =>
                expect(describeChart({summary: remember(groups, createQuery({groupBy}, functionName))})).toEqual({
                    categories,
                    format: 'number',
                    series: [{color: 0, label: 'Total', values}],
                    title: 'Requests',
                    type: 'bar',
                });

            expectValues('COUNT', [2, 0, 1]);
            expectValues('SUM', [2, 0, 1]);
            expectValues('AVERAGE', [2, null, 1]);
            expectValues('MINIMUM', [2, null, 1]);
            expectValues('MAXIMUM', [2, null, 1]);
        });

        it('fills years with five digits', () => {
            const groups = [
                {created: '9999-01-01', total: 2},
                {created: '+10001-01-01', total: 1},
            ];

            expect(
                getValues(
                    draw({summary: remember(groups, createQuery({groupBy: [{column: 'created', unit: 'YEAR'}]}))})
                )
            ).toEqual({Total: [2, 0, 1]});
        });

        it('does not fill texts, also when only some look like a date', () => {
            const groups = [
                {created: '2026-10-01', total: 2},
                {created: 'later', total: 1},
            ];

            const description = draw({summary: remember(groups, createQuery({groupBy: [{column: 'created'}]}))});

            expect(description.categories).toEqual(['2026-10-01', 'later']);
        });

        it('fills in descending order when sorted that way', () => {
            const groups = [
                {created: '2026-12-01', total: 1},
                {created: '2026-10-01', total: 2},
            ];
            const query = createQuery({sorts: [{column: 'created', direction: 'DESC'}]});

            const description = draw({summary: remember(groups, query)});

            expect(description.categories).toEqual(['Dec 2026', 'Nov 2026', 'Oct 2026']);
            expect(getValues(description)).toEqual({Total: [1, 0, 2]});
        });

        it('keeps the order of a sort by a measure and fills nothing', () => {
            const groups = [
                {created: '2026-12-01', total: 5},
                {created: '2026-10-01', total: 2},
            ];
            const query = createQuery({sorts: [{column: 'total', direction: 'DESC'}]});

            expect(draw({summary: remember(groups, query)}).categories).toEqual(['Dec 2026', 'Oct 2026']);
        });

        it('names a key that is not a date', () => {
            const summary = remember([{created: 'not a date', total: 1}], createQuery());

            expect(() => describeChart({summary})).toThrow('not a date');
            expect(() => describeChart({summary})).not.toThrow(chartDescription.ChartMistakeError);
        });

        it('draws several measures, each with its own missing value', () => {
            const groups = [
                {average: 7, created: '2026-10-01', total: 2},
                {average: 8, created: '2026-12-01', total: 1},
            ];
            const query = createQuery({
                measures: [
                    {function: 'COUNT', name: 'total'},
                    {column: 'amount', function: 'AVERAGE', name: 'average'},
                ],
            });

            const description = draw({series: [{key: 'total'}, {key: 'average'}], summary: remember(groups, query)});

            expect(description.series).toEqual([
                {color: 0, label: 'total', values: [2, 0, 1]},
                {color: 1, label: 'average', values: [7, null, 8]},
            ]);
        });
    });

    describe('splitBy of a summary', () => {
        const GROUPS = [
            {created: '2026-10-01', status: 'open', total: 1},
            {created: '2026-12-01', status: 'closed', total: 2},
            {created: '2026-12-01', status: 'open', total: 3},
        ];

        const describeSplit = (query: Partial<SummaryQueryI>, isTruncated = false, groups: GroupsType = GROUPS) =>
            draw({
                splitBy: 'status',
                summary: remember(groups, createQuery({groupBy: [MONTH, STATUS], ...query}), isTruncated),
            });

        it('gives a series per value and 0 for a missing pair of a count', () => {
            const description = describeSplit({});

            expect(description.categories).toEqual(['Oct 2026', 'Nov 2026', 'Dec 2026']);
            expect(description.series).toEqual([
                {color: 0, label: 'open', values: [1, 0, 3]},
                {color: 1, label: 'closed', values: [0, 0, 2]},
            ]);
        });

        it('leaves a gap for a missing pair of an average', () => {
            expect(getValues(describeSplit({measures: [{function: 'AVERAGE', name: 'total'}]}))).toEqual({
                closed: [null, null, 2],
                open: [1, null, 3],
            });
        });

        it('orders the series, not the dates, by a sort of the splitBy column', () => {
            const groups = [
                {created: '2026-12-01', status: 'closed', total: 2},
                {created: '2026-10-01', status: 'open', total: 1},
                {created: '2026-12-01', status: 'open', total: 3},
            ];

            const description = describeSplit({sorts: [{column: 'status', direction: 'ASC'}]}, false, groups);

            expect(description.categories).toEqual(['Oct 2026', 'Nov 2026', 'Dec 2026']);
            expect(description.series.map(({label}) => label)).toEqual(['closed', 'open']);
        });

        it('takes x from the second grouping', () => {
            const groups = [
                {created: '2026-12-01', status: 'closed', total: 2},
                {created: '2026-10-01', status: 'open', total: 1},
            ];

            const description = describeSplit({groupBy: [STATUS, MONTH]}, false, groups);

            expect(description.categories).toEqual(['Oct 2026', 'Nov 2026', 'Dec 2026']);
            expect(getValues(description)).toEqual({closed: [0, 0, 2], open: [1, 0, 0]});
        });

        it('fills only x and orders dates as series', () => {
            const groups = [
                {created: '2026-12-01', status: 'closed', total: 2},
                {created: '2026-10-01', status: 'open', total: 1},
            ];

            const description = draw({
                splitBy: 'created',
                summary: remember(groups, createQuery({groupBy: [STATUS, MONTH]})),
                x: 'status',
            });

            expect(description.categories).toEqual(['closed', 'open']);
            expect(description.series.map(({label}) => label)).toEqual(['Oct 2026', 'Dec 2026']);
        });

        it.each<[string, Partial<SummaryQueryI>, number | null]>([
            ['without a sort', {}, 0],
            ['sorted by the first grouping', {sorts: [{column: 'created', direction: 'ASC'}]}, 0],
            ['sorted by the second grouping', {sorts: [{column: 'status', direction: 'DESC'}]}, null],
            ['with x as the second grouping', {groupBy: [STATUS, MONTH]}, 0],
        ])('gives a missing pair of cut-off groups %s the value %s', (_, query, missing) => {
            const description = describeSplit(query, true);

            expect(description.note).toBe(NOT_ALL_GROUPS);
            expect(getValues(description)).toEqual({closed: [missing, missing, 2], open: [1, missing, 3]});
        });

        it('gives a missing period of cut-off groups with one grouping the value 0', () => {
            const groups = [
                {created: '2026-10-01', total: 1},
                {created: '2026-12-01', total: 3},
            ];

            expect(getValues(draw({summary: remember(groups, createQuery(), true)}))).toEqual({Total: [1, 0, 3]});
        });

        it('leaves gaps in cut-off groups with a single value of the first grouping', () => {
            const groups = [
                {created: '2026-10-01', status: 'open', total: 1},
                {created: '2026-12-01', status: 'open', total: 3},
            ];

            expect(getValues(describeSplit({groupBy: [STATUS, MONTH]}, true, groups))).toEqual({open: [1, null, 3]});
        });

        it('leaves gaps in cut-off groups sorted by a measure', () => {
            const description = describeSplit({sorts: [{column: 'total', direction: 'DESC'}]}, true);

            expect(description.categories).toEqual(['Oct 2026', 'Dec 2026']);
            expect(getValues(description)).toEqual({closed: [null, 2], open: [1, 3]});
        });
    });

    describe('values that look alike', () => {
        const BLANKS = [
            {status: ' ', total: 3},
            {status: '\u00a0', total: 4},
            {status: 'a', total: 1},
            {status: null, total: 2},
        ];

        it('keeps blank texts of a summary apart from no value', () => {
            const {categories, series} = draw({
                summary: remember(BLANKS, createQuery({groupBy: [STATUS]})),
                x: 'status',
            });

            expect(categories).toEqual(['No value', 'No value', 'a', 'No value']);
            expect(series[0].values).toEqual([3, 4, 1, 2]);
        });

        it('keeps blank texts apart as series', () => {
            const groups = BLANKS.map((group) => ({...group, created: '2026-10-01'}));

            const {series} = draw({
                splitBy: 'status',
                summary: remember(groups, createQuery({groupBy: [MONTH, STATUS]})),
            });

            expect(series.map(({label, values}) => [label, ...values])).toEqual([
                ['No value', 3],
                ['No value', 4],
                ['a', 1],
                ['No value', 2],
            ]);
        });

        it('keeps blank texts of rows apart', () => {
            const {series} = draw({data: BLANKS.map((row) => ({...row, month: 'Oct'})), splitBy: 'status', x: 'month'});

            expect(series.map(({values}) => values[0])).toEqual([3, 4, 1, 2]);
        });

        it('does not take two spellings of a day for days', () => {
            const groups = [
                {created: '2026-12-01', total: 3},
                {created: '02026-12-01', total: 2},
            ];

            const {categories, series} = draw({
                summary: remember(groups, createQuery({groupBy: [{column: 'created'}]})),
            });

            expect(categories).toEqual(['2026-12-01', '02026-12-01']);
            expect(series[0].values).toEqual([3, 2]);
        });

        it('shows no number when two groups meet in one place', () => {
            const groups = [
                {created: '2026-12-01', total: 3},
                {created: '2026-12-02', total: 2},
            ];

            expect(() => describeChart({summary: remember(groups, createQuery())})).toThrow(
                "Two groups of the summary have the same 'created'."
            );
        });
    });

    describe('links', () => {
        const CUSTOMER = 'customer';
        const DAY = '2026-12-01';

        interface CustomerI {
            created?: string;
            id: null | number | string;
            label?: string;
            total: number;
        }

        const SMITHS: CustomerI[] = [
            {id: 1, label: 'smith', total: 3},
            {id: 3, label: 'smith', total: 2},
            {id: null, total: 1},
        ];

        const load = async (customers: CustomerI[], options: Partial<SummaryOptionsI> = {}) => {
            const {settleRequest} = await import('../calls');

            const postMessage = vi.spyOn(self, 'postMessage').mockImplementation(() => undefined);

            const answer = summaries.loadSummary('requests', {
                groupBy: CUSTOMER,
                measures: {total: 'count'},
                ...options,
            });

            const [{id: callId}] = postMessage.mock.calls.at(-1) as unknown as [{id: number}];

            const groups = customers.map(({created = DAY, id, label, total}) => ({
                keys: {
                    ...(options.groupBy ? {created} : {}),
                    customer: id === null ? null : {id, label},
                },
                values: {total},
            }));

            settleRequest({
                id: callId,
                kind: 'result',
                value: {groups, isTruncated: false, timeZone: 'UTC'},
                version: 1,
            });

            const {groups: loadedGroups} = await answer;

            return {error: null, groups: loadedGroups, isLoading: false};
        };

        const loadPerMonth = (customers: CustomerI[]) =>
            load(customers, {groupBy: [{column: 'created', unit: 'month'}, CUSTOMER]});

        const drawCustomers = async (customers: CustomerI[], options: Partial<ChartOptionsI> = {}) =>
            draw({summary: await load(customers), x: CUSTOMER, ...options});

        const getSeries = ({series}: DrawnDescriptionType) => series.map(({label, values}) => [label, values]);

        afterEach(() => {
            vi.restoreAllMocks();
        });

        it('are categories of their own, with their ids, when their names are the same', async () => {
            const {categories, series} = await drawCustomers([...SMITHS, {id: 4, label: 'adams', total: 1}]);

            expect(categories).toEqual(['smith (1)', 'smith (3)', 'adams', 'No value']);
            expect(series[0].values).toEqual([3, 2, 1, 1]);
        });

        it('are slices with colors of their own', async () => {
            const {series} = await drawCustomers(SMITHS, {type: 'pie'});

            expect(series).toEqual([
                {color: 0, label: 'smith (1)', values: [3]},
                {color: 1, label: 'smith (3)', values: [2]},
                {color: 2, label: 'No value', values: [1]},
            ]);
        });

        it('are series that keep their colors in another chart', async () => {
            await drawCustomers(SMITHS, {type: 'pie'});

            const {series} = draw({
                splitBy: CUSTOMER,
                summary: await loadPerMonth([SMITHS[1], SMITHS[0], SMITHS[2]]),
            });

            expect(series).toEqual([
                {color: 1, label: 'smith (3)', values: [2]},
                {color: 0, label: 'smith (1)', values: [3]},
                {color: 2, label: 'No value', values: [1]},
            ]);
        });

        it('are added up by size beside a customer named "Other" and none', async () => {
            const customers = [
                {id: 1, label: 'Other', total: 20},
                {id: null, total: 19},
                ...Array.from({length: 8}, (_, index) => ({id: index + 2, label: 'smith', total: 10 - index})),
            ];

            const {series} = await drawCustomers(customers, {type: 'pie'});

            expect(series.map(({color, label, values}) => [color, label, values[0]])).toEqual([
                [0, 'Other', 20],
                [1, 'No value', 19],
                [2, 'smith (2)', 10],
                [3, 'smith (3)', 9],
                [4, 'smith (4)', 8],
                [5, 'smith (5)', 7],
                [6, 'smith (6)', 6],
                [8, 'Other', 12],
            ]);

            const split = draw({splitBy: CUSTOMER, summary: await loadPerMonth(customers)});

            expect(split.series.at(-1)).toEqual({color: 8, label: 'Other', values: [12]});
            expect(split.series).toHaveLength(8);
        });

        it('are never days, whatever their names look like', async () => {
            const {categories} = await drawCustomers([
                {id: 1, label: '2026-12-01', total: 1},
                {id: 2, label: '2026-12-09', total: 3},
            ]);

            expect(categories).toEqual(['2026-12-01', '2026-12-09']);
        });

        it('have a name when their label is blank', async () => {
            const {categories} = await drawCustomers([{id: 5, label: ' ', total: 1}]);

            expect(categories).toEqual(['Entry 5']);
        });

        it('show the id also behind long names and names that differ only in spaces', async () => {
            const long = 'x'.repeat(300);

            const {categories} = await drawCustomers([
                {id: 1, label: `${long}a`, total: 1},
                {id: 2, label: `${long}b`, total: 1},
                {id: 3, label: 'ana  maria', total: 1},
                {id: 4, label: ' ana maria', total: 1},
            ]);

            expect(categories).toEqual([
                `${'x'.repeat(96)} (1)`,
                `${'x'.repeat(96)} (2)`,
                'ana maria (3)',
                'ana maria (4)',
            ]);
        });

        it('show no id when the same customer is there twice', () => {
            const customer = {id: 3, label: 'smith', values: {}};

            const {categories} = draw({
                data: [
                    {customer, total: 1},
                    {customer, total: 2},
                ],
                x: CUSTOMER,
            });

            expect(categories).toEqual(['smith', 'smith']);
        });

        it('are apart in data, as linked rows, as groups, with a share and in new objects', async () => {
            const {groups} = await load(SMITHS);

            const rows = SMITHS.map(({id, label, total}) => ({customer: id && {id, label, values: {}}, total}));

            const newGroups = groups.map(({customer, customerId, total}) => ({customer, customerId, total}));

            for (const data of [rows, groups, groups.map((group) => ({...group, share: 1})), newGroups]) {
                const splitRows = data.map((row) => ({created: 'Dec', ...row}));

                expect(getSeries(draw({data: splitRows, splitBy: CUSTOMER}))).toEqual([
                    ['smith (1)', [3]],
                    ['smith (3)', [2]],
                    ['No value', [1]],
                ]);
                expect(draw({data, x: CUSTOMER}).categories).toEqual(['smith (1)', 'smith (3)', 'No value']);
            }
        });

        it('stay apart beside rows the app adds', async () => {
            const {groups} = await load(SMITHS.slice(0, 2));

            const ownRows = [
                {customer: 'smith', total: 9},
                {customer: 'Walk-in', customerId: 0, total: 8},
            ];

            const data = [...groups, ...ownRows].map((row) => ({created: 'Dec', ...row}));

            expect(getSeries(draw({data, splitBy: CUSTOMER}))).toEqual([
                ['smith (1)', [3]],
                ['smith (3)', [2]],
                ['smith', [9]],
                ['Walk-in', [8]],
            ]);
        });

        it.each([
            [
                'two texts with one id',
                [
                    {created: 'Mon', item: 'apples', itemId: 7, total: 2},
                    {created: 'Tue', item: 'pears', itemId: 7, total: 3},
                ],
                [
                    ['apples', [2, null]],
                    ['pears', [null, 3]],
                ],
            ],
            [
                'an id of its own in every row',
                [
                    {created: 'Mon', item: 'open', itemId: 1, total: 2},
                    {created: 'Tue', item: 'open', itemId: 2, total: 3},
                ],
                [['open', [2, 3]]],
            ],
            [
                'an id in some rows',
                [
                    {created: 'Mon', item: 'open', itemId: 1, total: 2},
                    {created: 'Tue', item: 'open', total: 3},
                ],
                [['open', [2, 3]]],
            ],
        ])('are not made of ordinary data with %s', (_, data, series) => {
            expect(getSeries(draw({data, splitBy: 'item'}))).toEqual(series);
        });

        it('do not leave a mark on the same words of other data', async () => {
            await load(SMITHS);

            const drawRows = (rows: [string, string, number][]) =>
                getSeries(
                    draw({
                        data: rows.map(([created, customer, customerId], index) => ({
                            created,
                            customer,
                            customerId,
                            total: index,
                        })),
                        splitBy: CUSTOMER,
                    })
                );

            expect(
                drawRows([
                    ['Mon', 'smith', 1],
                    ['Tue', 'smith', 2],
                ])
            ).toEqual([['smith', [0, 1]]]);
            expect(
                drawRows([
                    ['Mon', 'smith', 1],
                    ['Tue', 'adams', 1],
                ])
            ).toEqual([
                ['smith', [0, null]],
                ['adams', [null, 1]],
            ]);
        });

        it('of two tables with one id but other names are not added up', async () => {
            const {groups: requests} = await load([{id: 7, label: 'apples', total: 2}]);
            const {groups: orders} = await load([{id: 7, label: 'pears', total: 3}]);

            const data = [
                ...requests.map((group) => ({created: 'Mon', ...group})),
                ...orders.map((group) => ({created: 'Tue', ...group})),
            ];

            expect(getSeries(draw({data, splitBy: CUSTOMER}))).toEqual([
                ['apples', [2, null]],
                ['pears', [null, 3]],
            ]);
        });

        it('are forgotten after 10,000 others, but not by the summary on screen', async () => {
            const summary = await load(SMITHS);

            const {hasRememberedLink} = await import('../links');

            const others = Array.from({length: 10_000}, (_, index) => ({
                id: index + 10,
                label: `customer ${index}`,
                total: 1,
            }));

            expect(hasRememberedLink(CUSTOMER, 1, 'smith')).toBe(true);

            await load(others.slice(0, 9_000));
            await load(SMITHS.slice(0, 1));
            await load(others.slice(9_000));

            expect(hasRememberedLink(CUSTOMER, 1, 'smith')).toBe(true);
            expect(hasRememberedLink(CUSTOMER, 3, 'smith')).toBe(false);
            expect(draw({summary, x: CUSTOMER}).categories).toEqual(['smith (1)', 'smith (3)', 'No value']);
        });

        it.each([
            [3, 5],
            [3, 3],
        ])('are not made of a date beside a measure with the name of an id, %i and %i', (first, last) => {
            const groups = [
                {created: '2026-10-01', createdId: first, total: 2},
                {created: '2026-12-01', createdId: last, total: 1},
            ];

            const {categories, series} = draw({summary: remember(groups, createQuery())});

            expect(categories).toEqual(['Oct 2026', 'Nov 2026', 'Dec 2026']);
            expect(series[0].values).toEqual([2, 0, 1]);
        });
    });

    describe('a sort in another case', () => {
        const GROUPS = [
            {created: '2026-12-01', total: 1},
            {created: '2026-10-01', total: 2},
        ];

        it.each(['bar', 'line'] as const)('still fills the dates of a %s', (type) => {
            const query = createQuery({sorts: [{column: 'Created', direction: 'DESC'}]});

            const description = draw({summary: remember(GROUPS, query, true), type});

            expect(description.categories).toEqual(['Dec 2026', 'Nov 2026', 'Oct 2026']);
            expect(getValues(description)).toEqual({Total: [1, 0, 2]});
        });
    });

    it('draws a line over texts that are sorted by a measure', () => {
        const query = createQuery({groupBy: [STATUS], sorts: [{column: 'total', direction: 'DESC'}]});

        const summary = remember(
            [
                {status: 'open', total: 2},
                {status: 'late', total: 1},
            ],
            query
        );

        expect(draw({summary, type: 'line', x: 'status'}).categories).toEqual(['open', 'late']);
    });

    describe('groups without a value', () => {
        const GROUPS = [
            {created: null, total: 9},
            {created: '2026-10-01', total: 2},
            {created: '2026-11-01', total: 1},
        ];

        it('are the last category', () => {
            const description = draw({summary: remember(GROUPS, createQuery())});

            expect(description.categories).toEqual(['Oct 2026', 'Nov 2026', 'No value']);
            expect(getValues(description)).toEqual({Total: [2, 1, 9]});
        });

        it('are left out of a line over dates, with a note', () => {
            const description = draw({summary: remember(GROUPS, createQuery()), type: 'line'});

            expect(description.categories).toEqual(['Oct 2026', 'Nov 2026']);
            expect(description.note).toBe('Rows without a date are not shown');
        });

        it('give a line no series that only they have', () => {
            const groups = [
                {created: '2026-10-01', status: 'open', total: 1},
                {created: null, status: 'late', total: 2},
            ];

            const {series} = draw({
                splitBy: 'status',
                summary: remember(groups, createQuery({groupBy: [MONTH, STATUS]})),
                type: 'line',
            });

            expect(series.map(({label}) => label)).toEqual(['open']);
        });

        it('leave nothing on a line when there is no date', () => {
            expect(
                describeChart({summary: remember([{created: null, total: 9}], createQuery()), type: 'line'})
            ).toEqual({message: NOTHING, note: 'Rows without a date are not shown', title: 'Requests'});
        });

        it('are a series beside a value with the same name', () => {
            const groups = [
                {created: '2026-10-01', status: null, total: 1},
                {created: '2026-10-01', status: 'No value', total: 2},
                {created: '2026-10-01', status: 'null', total: 3},
            ];

            const {series} = draw({
                splitBy: 'status',
                summary: remember(groups, createQuery({groupBy: [MONTH, STATUS]})),
            });

            expect(series).toEqual([
                {color: 0, label: 'No value', values: [2]},
                {color: 1, label: 'null', values: [3]},
                {color: 2, label: 'No value', values: [1]},
            ]);
        });
    });

    describe('notes', () => {
        const TWO_MONTHS = [
            {created: '2026-10-01', total: 2},
            {created: null, total: 1},
        ];

        it('are joined', () => {
            const summary = remember(TWO_MONTHS, createQuery(), true);

            expect(draw({summary, type: 'line'}).note).toBe(
                'Not all groups are shown. Rows without a date are not shown'
            );
        });

        it('of a missing pie take no colors', () => {
            const groups = [{status: 'late', total: 3}];

            describeChart({
                summary: remember(groups, createQuery({groupBy: [STATUS]}), true),
                type: 'pie',
                x: 'status',
            });

            const {series} = draw({data: [{status: 'open', total: 1}], type: 'pie', x: 'status'});

            expect(series[0].color).toBe(0);
        });

        it('replace a pie of cut-off groups', () => {
            expect(describeChart({summary: remember(TWO_MONTHS, createQuery(), true), type: 'pie'})).toEqual({
                message: NOT_ALL_GROUPS,
                title: 'Requests',
            });
        });
    });

    describe('more periods than fit', () => {
        const DAY = {column: 'created', unit: 'DAY' as const};

        const listWorkingDays = () => {
            const groups: GroupsType = [];

            for (let day = Date.UTC(2025, 0, 6); groups.length < 500; day += 86_400_000) {
                const date = new Date(day);

                if (date.getUTCDay() % 6 !== 0) {
                    groups.push({created: date.toISOString().slice(0, 10), total: 1});
                }
            }

            return groups;
        };

        it('keeps the newest 500', () => {
            const description = draw({summary: remember(listWorkingDays(), createQuery({groupBy: [DAY]}))});

            expect(description.categories).toHaveLength(500);
            expect(description.categories.at(-1)).toBe('Dec 4, 2026');
            expect(description.note).toBe('Not all groups are shown. The groups go from Jan 6, 2025 to Dec 4, 2026');
        });

        it('keeps the newest in descending order', () => {
            const query = createQuery({groupBy: [DAY], sorts: [{column: 'created', direction: 'DESC'}]});

            const {categories} = draw({summary: remember(listWorkingDays().reverse(), query)});

            expect(categories).toHaveLength(500);
            expect(categories[0]).toBe('Dec 4, 2026');
        });

        it('counts the category without a value', () => {
            const groups = [...listWorkingDays().slice(1), {created: null, total: 4}];

            const {categories} = draw({summary: remember(groups, createQuery({groupBy: [DAY]}))});

            expect(categories).toHaveLength(500);
            expect(categories.slice(-2)).toEqual(['Dec 4, 2026', 'No value']);
        });

        it('keeps fewer when there would be more than 2,000 marks', () => {
            const groups = listWorkingDays().map((group, index) => ({...group, status: `status ${index % 8}`}));

            const {categories, series} = draw({
                splitBy: 'status',
                summary: remember(groups, createQuery({groupBy: [DAY, STATUS]})),
            });

            expect(series).toHaveLength(8);
            expect(categories).toHaveLength(250);
        });

        it.each([
            ['0202-03-01', '2026-12-01', 'Mar 1, 202 to Dec 1, 2026', 'Dec 1, 2026'],
            ['2026-12-01', '+12026-12-01', 'Dec 1, 2026 to Dec 1, 12026', 'Dec 1, 12026'],
        ])('names the mistyped date of %s and %s', (first, last, range, newest) => {
            const groups = [
                {created: first, total: 1},
                {created: last, total: 1},
            ];

            const {categories, note} = draw({summary: remember(groups, createQuery({groupBy: [DAY]}))});

            expect(categories).toHaveLength(500);
            expect(categories.at(-1)).toBe(newest);
            expect(note).toBe(`Not all groups are shown. The groups go from ${range}`);
        });

        it('keeps fewer for several measures', () => {
            const names = ['a', 'b', 'c', 'd', 'e'];

            const groups = listWorkingDays().map((group) => ({...group, a: 1, b: 1, c: 1, d: 1, e: 1}));
            const measures = names.map((name) => ({column: 'amount', function: 'SUM' as const, name}));

            const {categories} = draw({
                series: names.map((key) => ({key})),
                summary: remember(groups, createQuery({groupBy: [DAY], measures})),
            });

            expect(categories).toHaveLength(400);
        });

        it('names the days of the first and the last week', () => {
            const groups = [
                {created: '2000-01-03', total: 1},
                {created: '2026-11-30', total: 1},
            ];
            const query = createQuery({groupBy: [{column: 'created', unit: 'WEEK'}]});

            expect(draw({summary: remember(groups, query)}).note).toBe(
                'Not all groups are shown. The groups go from Jan 3, 2000 to Nov 30, 2026'
            );
        });

        it('says it once when groups were cut off too', () => {
            const summary = remember(listWorkingDays(), createQuery({groupBy: [DAY]}), true);

            expect(draw({summary}).note).toBe(
                'Not all groups are shown. The groups go from Jan 6, 2025 to Dec 4, 2026'
            );
        });
    });

    describe('data', () => {
        it('is neither filled nor added up', () => {
            const data = [
                {created: '2026-12-01', total: 1},
                {created: '2026-10-01', total: 2},
                {created: '2026-12-01', total: 3},
            ];

            const description = draw({data});

            expect(description.categories).toEqual(['2026-12-01', '2026-10-01', '2026-12-01']);
            expect(getValues(description)).toEqual({Total: [1, 2, 3]});
        });

        it('is split and leaves a gap for a missing pair', () => {
            const description = draw({
                data: [
                    {created: 'Oct', status: 'open', total: 1},
                    {created: 'Nov', status: 'closed', total: 2},
                ],
                splitBy: 'status',
            });

            expect(description.categories).toEqual(['Oct', 'Nov']);
            expect(getValues(description)).toEqual({closed: [null, 2], open: [1, null]});
        });

        it('refuses two rows with the same pair', () => {
            const row = {month: 'Oct', status: 'open', total: 1};

            expectMistake(
                {data: [row, {...row}], splitBy: 'status', x: 'month'},
                "Two rows have the same 'month' and 'status'. Use useSummary to add them up."
            );
        });

        it('has the note of cut-off groups and of a page of a table', () => {
            const groups = [
                {created: 'Oct', total: 1},
                {created: 'Nov', total: 2},
            ];
            const rows = [{created: 'Oct', total: 1}];

            remember(groups, createQuery(), true);

            summaries.rememberPartialRows(rows, 'Not all rows are shown');

            expect(draw({data: groups.filter(({total}) => total > 1)}).note).toBe(NOT_ALL_GROUPS);
            expect(draw({data: rows}).note).toBe('Not all rows are shown');
            expect(describeChart({data: rows, type: 'pie'})).toEqual({
                message: 'Not all rows are shown',
                title: 'Requests',
            });
        });

        it('reads numbers from numbers and decimal text', () => {
            const values = [1, '12.50', '-3', '1e5', '.5', ' 7 ', null, undefined, '', ' ', NaN, Infinity, '1e999'];

            expect(getValues(draw({data: values.map((total, index) => ({created: index, total}))}))).toEqual({
                Total: [1, 12.5, -3, 100_000, 0.5, 7, null, null, null, null, null, null, null],
            });
        });

        it.each([[true], ['0x10'], ['12 EUR'], ['Infinity'], [{amount: 1}]])('refuses %j as a number', (total) => {
            expectMistake({data: [{created: 'Oct', total}]}, "The column 'total' holds");
        });

        it('writes categories as text', () => {
            const values = [true, false, 12, 'Oct', null, undefined, ''];

            expect(draw({data: values.map((created) => ({created, total: 1}))}).categories).toEqual([
                'Yes',
                'No',
                '12',
                'Oct',
                'No value',
                'No value',
                'No value',
            ]);
        });

        it('refuses an object as a category', () => {
            expectMistake({data: [{created: {}, total: 1}]}, "The column 'created' holds");
        });

        it('cuts long texts without breaking a character', () => {
            const description = draw({
                data: [{created: `${'a'.repeat(99)}\u{1f600}`, total: 1}],
                title: 'b'.repeat(300),
            });

            expect(description.categories).toEqual(['a'.repeat(99)]);
            expect(description.title).toHaveLength(200);
        });
    });

    describe('many series', () => {
        const createGroups = (count: number) =>
            Array.from({length: count}, (_, index) => ({
                created: '2026-10-01',
                status: index === 0 ? 'Other' : `status ${index}`,
                total: index === 0 ? -100 : index,
            }));

        const describeStatuses = (functionName: SummaryFunctionType, count = 10) =>
            describeChart({
                splitBy: 'status',
                summary: remember(createGroups(count), createQuery({groupBy: [MONTH, STATUS]}, functionName)),
            });

        it('keeps the seven largest totals and adds up the others', () => {
            const {series} = describeStatuses('SUM') as DrawnDescriptionType;

            expect(series.map(({color, label, values}) => [color, label, values[0]])).toEqual([
                [0, 'Other', -100],
                [1, 'status 4', 4],
                [2, 'status 5', 5],
                [3, 'status 6', 6],
                [4, 'status 7', 7],
                [5, 'status 8', 8],
                [6, 'status 9', 9],
                [8, 'Other', 6],
            ]);
        });

        it('shows eight as they are', () => {
            const {series} = describeStatuses('COUNT', 8) as DrawnDescriptionType;

            expect(series.map(({color}) => color)).toEqual([0, 1, 2, 3, 4, 5, 6, 7]);
        });

        it('leaves a gap in "Other" when one of its values may have been cut off', () => {
            const groups = [...createGroups(10), {created: '2026-11-01', status: 'status 9', total: 5}];
            const query = createQuery({groupBy: [MONTH, STATUS], sorts: [{column: 'status', direction: 'ASC'}]});

            const {series} = draw({splitBy: 'status', summary: remember(groups, query, true)});

            expect(series.at(-1)).toEqual({color: 8, label: 'Other', values: [6, null]});
        });

        it('refuses to add up averages and data', () => {
            const message = {message: TOO_MANY_SERIES, title: 'Requests'};

            expect(describeStatuses('AVERAGE')).toEqual(message);
            expect(describeChart({data: createGroups(9), splitBy: 'status'})).toEqual(message);
        });
    });

    describe('a pie', () => {
        const describePie = (totals: unknown[], functionName: SummaryFunctionType = 'COUNT') =>
            describeChart({
                summary: remember(
                    totals.map((total, index) => ({status: `status ${index}`, total})),
                    createQuery({groupBy: [STATUS]}, functionName)
                ),
                type: 'pie',
                x: 'status',
            });

        it('is one category with a series per slice, by size and without 0', () => {
            expect(describePie([1, 0, 3, 2])).toEqual({
                categories: ['Total'],
                format: 'number',
                series: [
                    {color: 0, label: 'status 2', values: [3]},
                    {color: 1, label: 'status 3', values: [2]},
                    {color: 2, label: 'status 0', values: [1]},
                ],
                title: 'Requests',
                type: 'pie',
            });
        });

        it('has at most eight slices with "Other"', () => {
            const {series} = describePie([1, 2, 3, 4, 5, 6, 7, 8, 9], 'SUM') as DrawnDescriptionType;

            expect(series).toHaveLength(8);
            expect(series[6]).toEqual({color: 6, label: 'status 2', values: [3]});
            expect(series[7]).toEqual({color: 8, label: 'Other', values: [3]});
        });

        it('shows a sentence when all values are 0 or one is negative', () => {
            expect(describePie([0, 0])).toEqual({message: NOTHING, title: 'Requests'});
            expect(describePie([5, -1], 'SUM')).toEqual({
                message: "A pie can't show negative values",
                title: 'Requests',
            });
        });

        it('gives two slices with the same name two colors', () => {
            const {series} = draw({
                data: [
                    {created: 'Acme', total: 2},
                    {created: 'Acme', total: 1},
                ],
                type: 'pie',
            });

            expect(series).toEqual([
                {color: 0, label: 'Acme', values: [2]},
                {color: 1, label: 'Acme', values: [1]},
            ]);
        });

        it('leaves out rows without a number and says so', () => {
            const data = [
                {status: 'a', total: 3},
                {status: 'b', total: null},
                {status: 'c', total: '1e999'},
                {status: 'd', total: 0},
            ];
            const note = 'Rows without a number are not shown';

            const description = draw({data, type: 'pie', x: 'status'});

            expect(description.note).toBe(note);
            expect(description.series.map(({label}) => label)).toEqual(['a']);
            expect(describeChart({data: data.slice(1, 3), type: 'pie', x: 'status'})).toEqual({
                message: NOTHING,
                note,
                title: 'Requests',
            });
            expect(draw({data: [data[0], data[3]], type: 'pie', x: 'status'}).note).toBeUndefined();
        });

        it('gives a value the color it has in a split summary', () => {
            describePie([1, 2, 3]);

            const groups = [
                {created: '2026-10-01', status: 'status 0', total: 1},
                {created: '2026-10-01', status: 'status 2', total: 1},
            ];

            const {series} = draw({
                splitBy: 'status',
                summary: remember(groups, createQuery({groupBy: [MONTH, STATUS]})),
            });

            expect(series.map(({color}) => color)).toEqual([2, 0]);
        });

        it('gives a value the color it has in another chart', () => {
            describePie([1, 2, 3]);

            const {series} = draw({
                data: [
                    {created: 'Oct', status: 'status 0', total: 1},
                    {created: 'Oct', status: 'status 2', total: 1},
                ],
                splitBy: 'status',
            });

            expect(series.map(({color}) => color)).toEqual([2, 0]);
        });
    });

    describe('limits', () => {
        const createRows = (categories: number, series: number) =>
            Array.from({length: categories * series}, (_, index) => ({
                created: `category ${Math.floor(index / series)}`,
                status: index % series,
                total: 1,
            }));

        it.each([
            [500, 1],
            [250, 8],
        ])('shows %i categories with %i series', (categories, series) => {
            expect(draw({data: createRows(categories, series), splitBy: 'status'}).categories).toHaveLength(categories);
        });

        it.each([
            [501, 1],
            [251, 8],
        ])('shows a sentence for %i categories with %i series', (categories, series) => {
            expect(describeChart({data: createRows(categories, series), splitBy: 'status'})).toEqual({
                message: TOO_MANY_POINTS,
                title: 'Requests',
            });
        });
    });

    describe('without an answer for these options', () => {
        const ERROR = new Error('The call failed');
        const GROUPS = [{status: 'open', total: 1}];

        const NEW_OPTIONS = {
            format: 'percent',
            series: [{key: 'share'}],
            splitBy: 'created',
            title: 'Share',
            x: 'priority',
        };

        const rememberStatus = () => remember(GROUPS, createQuery({groupBy: [STATUS]}));

        it('says that it loads before the first answer', () => {
            expect(describeChart({summary: {error: null, groups: [], isLoading: true}})).toEqual({
                message: 'Loading\u2026',
                title: 'Requests',
            });
        });

        it('shows the error of a failed first call', () => {
            expect(describeChart({summary: {error: ERROR, groups: [], isLoading: false}})).toEqual({
                message: 'The call failed',
                title: 'Requests',
            });
        });

        it('says that there is nothing', () => {
            const message = {message: NOTHING, title: 'Requests'};

            expect(describeChart({summary: remember([], createQuery())})).toEqual(message);
            expect(describeChart({data: []})).toEqual(message);
            expect(describeChart({data: [], type: 'pie'})).toEqual(message);
        });

        it('keeps the chart during a reload after a write without a note', () => {
            expect(draw({summary: rememberStatus(), x: 'status'}).note).toBeUndefined();
        });

        it('marks old groups while other ones load and after an error', () => {
            const summary = rememberStatus();

            expect(draw({summary: {...summary, isLoading: true}, x: 'status'}).note).toBe('Loading\u2026');
            expect(draw({summary: {...summary, error: ERROR}, x: 'status'}).note).toBe('The call failed');
        });

        it('joins these notes with the others', () => {
            const summary = remember(GROUPS, createQuery({groupBy: [STATUS]}), true);

            expect(draw({summary: {...summary, isLoading: true}, x: 'status'}).note).toBe(
                'Not all groups are shown. Loading\u2026'
            );
            expect(describeChart({summary: {...summary, isLoading: true}, type: 'pie', x: 'status'})).toEqual({
                message: NOT_ALL_GROUPS,
                note: 'Loading\u2026',
                title: 'Requests',
            });
        });

        it.each([
            ['Loading\u2026', {isLoading: true}],
            ['The call failed', {error: ERROR}],
        ])('describes the old groups with the old options and the note %s', (note, state) => {
            const summary = rememberStatus();

            const answeredOptions: ChartOptionsI = {
                series: TOTAL,
                summary,
                title: 'Requests',
                type: 'bar',
                x: 'status',
            };
            const options: ChartOptionsI = {...NEW_OPTIONS, summary: {...summary, ...state}, type: 'line'};

            const shownOptions = chartDescription.getShownOptions(options, answeredOptions);

            expect(chartDescription.createChartDescription(shownOptions, 'en')).toEqual({
                categories: ['open'],
                format: 'number',
                note,
                series: [{color: 0, label: 'Total', values: [1]}],
                title: 'Requests',
                type: 'bar',
            });
        });

        it('takes the new options for new groups, for an answer and for data', () => {
            const summary = rememberStatus();

            const answeredOptions: ChartOptionsI = {
                series: TOTAL,
                summary,
                title: 'Requests',
                type: 'bar',
                x: 'status',
            };
            const newGroups = {groups: [], isLoading: true};

            for (const options of [{summary}, {data: GROUPS}, {summary: newGroups}]) {
                const newOptions: ChartOptionsI = {...NEW_OPTIONS, ...options, type: 'line'};

                expect(chartDescription.getShownOptions(newOptions, answeredOptions)).toBe(newOptions);
                expect(chartDescription.getShownOptions(newOptions, undefined)).toBe(newOptions);
            }

            const brokenOptions = {...NEW_OPTIONS, summary: {isLoading: true}, type: 'bar'} as unknown as ChartOptionsI;

            expect(chartDescription.getShownOptions(brokenOptions, undefined)).toBe(brokenOptions);

            expect(chartDescription.isAnswered({...answeredOptions})).toBe(true);
            expect(chartDescription.isAnswered({...answeredOptions, summary: newGroups})).toBe(false);
            expect(chartDescription.isAnswered({...answeredOptions, summary: {...summary, error: ERROR}})).toBe(false);
        });

        it('keeps what is drawn while a summary without groups loads', () => {
            const summary = {...rememberStatus(), error: ERROR};

            const summaryOptions: ChartOptionsI = {series: TOTAL, summary, title: 'Old', type: 'bar', x: 'status'};
            const dataOptions: ChartOptionsI = {data: GROUPS, series: TOTAL, title: 'Old', type: 'bar', x: 'status'};

            const loadingOptions: ChartOptionsI = {
                ...NEW_OPTIONS,
                summary: {groups: [], isLoading: true},
                type: 'bar',
            };

            const getOptions = (options: ChartOptionsI, drawnOptions?: ChartOptionsI) =>
                chartDescription.getShownOptions(options, undefined, drawnOptions);

            expect(getOptions(loadingOptions, summaryOptions)).toEqual({
                ...summaryOptions,
                summary: {error: null, groups: summary.groups, isLoading: true},
            });
            expect(getOptions(loadingOptions, dataOptions)).toBe(loadingOptions);
            expect(getOptions(loadingOptions)).toBe(loadingOptions);

            const brokenOptions = {...NEW_OPTIONS, summary: {isLoading: true}} as unknown as ChartOptionsI;

            expect(chartDescription.getShownOptions(brokenOptions, dataOptions, dataOptions)).toBe(brokenOptions);

            for (const otherSummary of [
                {error: ERROR, groups: []},
                {groups: GROUPS, isLoading: true},
            ]) {
                const otherOptions: ChartOptionsI = {...NEW_OPTIONS, summary: otherSummary, type: 'bar'};

                expect(getOptions(otherOptions, summaryOptions)).toBe(otherOptions);
            }
        });

        it('takes an empty list of series only beside no rows', () => {
            const message = 'Write the numbers to show as a list';
            const options: Partial<ChartOptionsI> = {series: [], x: 'status'};

            const emptySummary = remember([], createQuery({groupBy: [STATUS]}));

            expect(describeChart({...options, data: []})).toEqual({message: NOTHING, title: 'Requests'});
            expect(describeChart({...options, data: [], type: 'pie'})).toEqual({message: NOTHING, title: 'Requests'});
            expect(describeChart({...options, summary: emptySummary})).toEqual({message: NOTHING, title: 'Requests'});
            expect(describeChart({...options, summary: {groups: [], isLoading: true}})).toEqual({
                message: 'Loading\u2026',
                title: 'Requests',
            });

            expectMistake({...options, data: GROUPS}, message);
            expectMistake({...options, summary: rememberStatus()}, message);
            expectMistake({...options, data: [], series: undefined}, message);
            expectMistake({...options, data: [], series: [{key: ''}]}, message);
        });

        it('reports no mistake for options that do not fit the old groups', () => {
            const summary = rememberStatus();

            expect(describeChart({...NEW_OPTIONS, summary: {...summary, isLoading: true}})).toEqual({
                message: 'Loading\u2026',
                title: 'Share',
            });
            expect(describeChart({...NEW_OPTIONS, summary: {...summary, error: ERROR}})).toEqual({
                message: 'The call failed',
                title: 'Share',
            });
        });
    });

    describe('mistakes with a summary', () => {
        const summarizeNothing = (query: Partial<SummaryQueryI>, functionName?: SummaryFunctionType) =>
            remember([], createQuery(query, functionName));

        it('refuses groups it does not know', () => {
            const message = "Pass the result of useSummary unchanged, or use 'data'.";

            expectMistake({summary: {groups: [{created: '2026-10-01', total: 1}]}}, message);
            expectMistake({summary: [] as unknown as ChartOptionsI['summary']}, message);
        });

        it('are found while the table is empty', () => {
            expectMistake({summary: summarizeNothing({groupBy: undefined})}, "Add groupBy: 'created'");
            expectMistake({summary: summarizeNothing({}), x: 'month'}, "Write x: 'created'.");
            expectMistake(
                {summary: summarizeNothing({groupBy: [MONTH, STATUS]})},
                "The summary is grouped by 'created' and 'status'. Add splitBy: 'status'."
            );
            expectMistake(
                {summary: summarizeNothing({groupBy: [MONTH, STATUS]}), x: 'status'},
                "The summary is grouped by 'created' and 'status'. Add splitBy: 'created'."
            );
            expectMistake(
                {splitBy: 'priority', summary: summarizeNothing({groupBy: [MONTH, STATUS]})},
                "Write splitBy: 'status'."
            );
            expectMistake({splitBy: 'status', summary: summarizeNothing({})}, "Add 'status' to groupBy");
            expectMistake(
                {splitBy: 'created', summary: summarizeNothing({})},
                "'splitBy' must name another column than 'x'."
            );
            expectMistake({series: [{key: 'cost'}], summary: summarizeNothing({})}, "Its measures are 'total'.");
            expectMistake({summary: summarizeNothing({}, 'AVERAGE'), type: 'pie'}, 'a count or a sum');
            expectMistake({summary: summarizeNothing({groupBy: [MONTH, STATUS]}), type: 'pie'}, 'Group by one column');
            expectMistake(
                {summary: summarizeNothing({sorts: [{column: 'total', direction: 'DESC'}]}), type: 'line'},
                "A line needs its dates in order. Leave out 'sort'."
            );
        });

        it('finds a line over days without a unit that are sorted by a measure', () => {
            const query = createQuery({
                groupBy: [{column: 'created'}],
                sorts: [{column: 'total', direction: 'DESC'}],
            });

            expectMistake(
                {summary: remember([{created: '2026-10-01', total: 1}], query), type: 'line'},
                'A line needs its dates in order.'
            );
        });

        it('names a measure that is not a number', () => {
            const summary = remember([{created: '2026-10-01', total: '2026-12-01'}], createQuery({}, 'MAXIMUM'));

            expectMistake({summary}, "The column 'total' holds");
        });
    });

    describe('mistakes with data', () => {
        it('names the columns there are', () => {
            const data = [{month: 'Oct', total: 1}, {status: 'open'}];
            const message = "The columns are 'month', 'total' and 'status'.";

            expectMistake({data}, `No row has the column 'created'. ${message}`);
            expectMistake({data, series: [{key: 'cost'}], x: 'month'}, `No row has the column 'cost'. ${message}`);
            expectMistake({data, splitBy: 'kind', x: 'month'}, `No row has the column 'kind'. ${message}`);
        });

        it('refuses anything but a list of rows', () => {
            expectMistake({data: {} as unknown as GroupsType}, 'a list of rows');
            expectMistake({data: [1] as unknown as GroupsType}, 'a list of rows');
        });
    });

    describe('mistakes with both', () => {
        it('refuses neither and both of summary and data', () => {
            expectMistake({}, "'summary'");
            expectMistake({data: [], summary: remember([], createQuery())}, 'not both');
        });

        it.each<[string, unknown, string]>([
            ['title', undefined, "Add 'title'"],
            ['title', ' ', "Add 'title'"],
            ['type', 'area', "'bar', 'line' or 'pie'"],
            ['x', undefined, "Add 'x'"],
            ['format', 'euro', "'number', 'percent' or a currency code"],
            ['format', 'E1R', "'number', 'percent' or a currency code"],
            ['series', undefined, "series: [{key: 'total', label: 'Total'}]"],
            ['series', [{label: 'Total'}], "series: [{key: 'total', label: 'Total'}]"],
            ['series', Array.from({length: 9}, () => ({key: 'total'})), 'at most 8'],
        ])('refuses the %s %j, also while loading', (name, value, message) => {
            expectMistake({data: [], [name]: value}, message);
            expectMistake({[name]: value, summary: {groups: [], isLoading: true}}, message);
        });

        it('refuses several series with splitBy or in a pie, and a pie with splitBy', () => {
            const series = [{key: 'total'}, {key: 'cost'}];

            expectMistake({data: [], series, splitBy: 'status'}, 'one entry');
            expectMistake({data: [], series, type: 'pie'}, 'one entry');
            expectMistake({data: [], splitBy: 'status', type: 'pie'}, "Leave out 'splitBy'");
        });

        it.each([
            [undefined, 'number'],
            ['percent', 'percent'],
            ['eur', 'EUR'],
            ['USD', 'USD'],
        ])('takes the format %s as %s', (format, expected) => {
            expect(draw({data: [{created: 'Oct', total: 1}], format}).format).toBe(expected);
        });
    });
});
