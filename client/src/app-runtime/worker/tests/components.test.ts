import {fireEvent, waitFor, within} from '@testing-library/dom';
import {afterEach, describe, expect, it, vi} from 'vitest';

import {createTestRuntime, stopTestRuntime} from './testRuntime';

import type {CallMessageI, DownloadMessageType} from '../protocol';

const WRONG_ADDRESS_MESSAGE =
    'A link needs a full address that starts with https:, http: or mailto:, has at most 2,000 characters and no user ' +
    'name or password.';

async function startView(view: string, state = `''`) {
    const runtime = await createTestRuntime();

    runtime.start(`
        import {useState} from 'react';
        import * as app from '@bytechef/app';

        const {
            Alert, Badge, Button, Card, Checkbox, Columns, Dialog, DownloadButton, Form, Input, Link, Page, Row, Select,
            Spinner, Stack, Stat, Table, Tabs, Textarea
        } = app;

        export default function App() {
            const [value, setValue] = useState(${state});

            return <section>${view}<output>{JSON.stringify(value)}</output></section>;
        }
    `);

    await waitFor(() => expect(runtime.root).not.toBeEmptyDOMElement());

    const getDownloads = () =>
        runtime.messages.filter((message): message is DownloadMessageType => message.kind === 'download');

    return {
        ...runtime,
        answerDownload: (error?: string) =>
            runtime.receiveMessage({error, id: getDownloads().at(-1)!.id, kind: 'result', version: 1}),
        getDownloads,
        output: runtime.root.querySelector('output')!,
        screen: within(runtime.root),
    };
}

async function renderView(view: string, state?: string) {
    const startedView = await startView(view, state);

    expect(startedView.getErrors()).toEqual([]);

    return startedView;
}

describe('components', () => {
    afterEach(stopTestRuntime);

    it('Page shows title, description, actions and content', async () => {
        const {screen} = await renderView(
            `<Page title="Requests" description="Ask here" actions={<Button>New</Button>}>Content</Page>`
        );

        expect(screen.getByRole('heading', {level: 1, name: 'Requests'})).toBeInTheDocument();
        expect(screen.getByText('Ask here')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New'})).toBeInTheDocument();
        expect(screen.getByText('Content')).toBeInTheDocument();
    });

    it('Card shows a header only with a title or actions', async () => {
        const {root, screen} = await renderView(`<Card title="Mine">One</Card><Card>Two</Card>`);

        expect(screen.getByRole('heading', {level: 2, name: 'Mine'})).toBeInTheDocument();
        expect(root.querySelectorAll('header')).toHaveLength(1);
    });

    it('Stack, Row and Columns lay out their children', async () => {
        const {screen} = await renderView(
            `<Stack gap={4}>Stack</Stack><Row>Row</Row><Columns count={3}>Columns</Columns>`
        );

        expect(screen.getByText('Stack')).toHaveStyle({gap: '4px'});
        expect(screen.getByText('Row')).toHaveStyle({gap: '12px'});
        expect(screen.getByText('Columns')).toHaveStyle({gridTemplateColumns: 'repeat(3, minmax(0, 1fr))'});
    });

    it('Button has a variant and a type, and ignores clicks while disabled', async () => {
        const {output, screen} = await renderView(`
            <Button onClick={() => setValue(value + 'a')}>Plain</Button>
            <Button disabled onClick={() => setValue(value + 'b')} type="submit" variant="danger">Off</Button>
        `);

        expect(screen.getByText('Plain')).toHaveClass('app-button', 'app-primary');
        expect(screen.getByText('Plain')).toHaveAttribute('type', 'button');
        expect(screen.getByText('Off')).toHaveClass('app-danger');
        expect(screen.getByText('Off')).toHaveAttribute('type', 'submit');

        fireEvent.click(screen.getByText('Off'));
        fireEvent.click(screen.getByText('Plain'));

        await waitFor(() => expect(output).toHaveTextContent('"a"'));
    });

    it('Form submits when the required fields are filled', async () => {
        const {output, screen} = await renderView(
            `<Form onSubmit={() => setValue({...value, sent: true})}>
                <Input
                    label="Item"
                    onChange={(event) => setValue({...value, item: event.target.value})}
                    required
                    value={value.item}
                />
                <Button type="submit">Send</Button>
            </Form>`,
            `{item: ''}`
        );

        fireEvent.click(screen.getByText('Send'));
        fireEvent.input(screen.getByLabelText('Item'), {target: {value: 'Desk'}});

        await waitFor(() => expect(output).toHaveTextContent('{"item":"Desk"}'));

        fireEvent.click(screen.getByText('Send'));

        await waitFor(() => expect(output).toHaveTextContent('{"item":"Desk","sent":true}'));
    });

    it.each(['Input', 'Textarea'])('%s shows label, hint, error and placeholder', async (name) => {
        const {output, screen} = await renderView(`
            <${name}
                error="Too short"
                hint="At least three"
                label="Reason"
                onChange={(event) => setValue(event.target.value)}
                placeholder="Why"
                value={value}
            />
        `);

        const field = screen.getByLabelText('Reason');

        expect(field).toHaveAttribute('aria-invalid', 'true');
        expect(field).toHaveAttribute('placeholder', 'Why');
        expect(screen.getByRole('alert')).toHaveTextContent('Too short');
        expect(screen.getByText('At least three')).toBeInTheDocument();

        fireEvent.input(field, {target: {value: 'Broken'}});

        await waitFor(() => expect(output).toHaveTextContent('"Broken"'));
    });

    it('Select takes options as text or as label and value', async () => {
        const {output, screen} = await renderView(`
            <Select label="Text" onChange={(event) => setValue(event.target.value)} options={['Ana', 'Ben']} value="Ana" />
            <Select
                label="Pairs"
                onChange={(event) => setValue(event.target.value)}
                options={[{label: 'High', value: 3}, {label: 'Low', value: 1}]}
                placeholder="Choose"
                value={value}
            />
        `);

        const getOptions = (label: string) =>
            [...screen.getByLabelText<HTMLSelectElement>(label).options].map((option) => [option.text, option.value]);

        expect(getOptions('Text')).toEqual([
            ['Ana', 'Ana'],
            ['Ben', 'Ben'],
        ]);
        expect(getOptions('Pairs')).toEqual([
            ['Choose', ''],
            ['High', '3'],
            ['Low', '1'],
        ]);
        expect(screen.getByLabelText('Pairs')).toHaveDisplayValue('Choose');

        fireEvent.change(screen.getByLabelText('Pairs'), {target: {value: '3'}});

        await waitFor(() => expect(output).toHaveTextContent('"3"'));
        await waitFor(() => expect(screen.getByLabelText('Pairs')).toHaveDisplayValue('High'));
    });

    it('Checkbox gives an event', async () => {
        const {output, screen} = await renderView(
            `<Checkbox checked={value} label="Done" onChange={(event) => setValue(event.target.checked)} />`,
            'false'
        );

        fireEvent.click(screen.getByLabelText('Done'));

        await waitFor(() => expect(output).toHaveTextContent('true'));

        expect(screen.getByLabelText('Done')).toBeChecked();
    });

    it.each(['Button', 'Checkbox', 'Input', 'Select', 'Textarea'])(
        '%s takes a ref that moves the focus',
        async (name) => {
            const {root, screen} = await renderView(`
            <${name} data-target label="Target" onChange={() => undefined} ref={(handle) => { window.handle = handle; }} />
            <b onClick={() => window.handle.focus()}>Move</b>
        `);

            fireEvent.click(screen.getByText('Move'));

            await waitFor(() => expect(root.querySelector('[data-target]')).toHaveFocus());
        }
    );

    it('Table shows cells, rendered cells and clicked rows', async () => {
        const {output, screen} = await renderView(`
            <Table
                columns={[
                    {key: 'name', title: 'Name'},
                    {align: 'right', key: 'amount', title: 'Amount'},
                    {key: 'state', render: (row) => <b>{row.amount === 0 ? 'None' : 'Some'}</b>, title: 'State'},
                ]}
                onRowClick={(row) => setValue(row.name)}
                rows={[
                    {amount: 0, id: 1, name: 'Paper'},
                    {amount: '12.000000001', id: '9007199254740993', name: null},
                ]}
            />
        `);

        const texts = screen.getAllByRole('row').map((row) => [...row.children].map((cell) => cell.textContent));

        expect(texts).toEqual([
            ['Name', 'Amount', 'State'],
            ['Paper', '0', 'None'],
            ['', '12.000000001', 'Some'],
        ]);
        expect(screen.getByText('Amount')).toHaveStyle({textAlign: 'right'});

        fireEvent.click(screen.getByText('Paper'));

        await waitFor(() => expect(output).toHaveTextContent('"Paper"'));
    });

    it('Table shows a linked row as its label', async () => {
        const {screen} = await renderView(`
            <Table
                columns={[{key: 'customer', title: 'Customer'}]}
                rowKey="customer"
                rows={[
                    {customer: {id: 1, label: 'smith', values: {}}},
                    {customer: {id: 3, label: 'smith', values: {}}},
                    {customer: null},
                ]}
            />
        `);

        expect(screen.getAllByRole('cell').map(({textContent}) => textContent)).toEqual(['smith', 'smith', '']);
    });

    it('Table keeps the row of a linked row in rowKey when the order changes', async () => {
        const {screen} = await renderView(`
            <Button onClick={() => setValue('turned')}>Turn</Button>
            <Table
                columns={[{key: 'customer', title: 'Customer'}]}
                rowKey="customer"
                rows={[
                    {customer: {id: 1, label: 'smith', values: {}}},
                    {customer: {id: 3, label: 'adams', values: {}}},
                ][value === 'turned' ? 'reverse' : 'slice']()}
            />
        `);

        const adams = screen.getByRole('cell', {name: 'adams'});

        fireEvent.click(screen.getByRole('button', {name: 'Turn'}));

        await waitFor(() =>
            expect(screen.getAllByRole('cell').map(({textContent}) => textContent)).toEqual(['adams', 'smith'])
        );

        expect(screen.getByRole('cell', {name: 'adams'})).toBe(adams);
    });

    it('Table says when it has no rows', async () => {
        const {screen} = await renderView(
            `<Table columns={[]} rows={[]} /><Table columns={[]} empty="No requests" rows={[]} />`
        );

        expect(screen.getByText('Nothing here yet')).toBeInTheDocument();
        expect(screen.getByText('No requests')).toBeInTheDocument();
    });

    it('Badge and Alert have a tone', async () => {
        const {screen} = await renderView(`
            <Badge>New</Badge><Badge tone="success">Paid</Badge>
            <Alert title="Note">Read this</Alert><Alert tone="error">Failed</Alert>
        `);

        expect(screen.getByText('New')).toHaveClass('app-badge', 'app-neutral');
        expect(screen.getByText('Paid')).toHaveClass('app-badge', 'app-success');
        expect(screen.getByText('Note').parentElement).toHaveClass('app-alert', 'app-info');
        expect(screen.getByText('Read this')).toBeInTheDocument();
        expect(screen.getByRole('alert')).toHaveTextContent('Failed');
    });

    it('Dialog opens and closes', async () => {
        const {screen} = await renderView(
            `<Button onClick={() => setValue(true)}>Open</Button>
            <Dialog actions={<Button>Save</Button>} onClose={() => setValue(false)} open={value} title="Adjust">
                Inside
            </Dialog>`,
            'false'
        );

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

        fireEvent.click(screen.getByText('Open'));

        const dialog = await screen.findByRole('dialog', {name: 'Adjust'});

        expect(within(dialog).getByRole('button', {name: 'Save'})).toBeInTheDocument();

        fireEvent.click(within(dialog).getByText('Inside'));
        fireEvent.click(within(dialog).getByRole('button', {name: 'Save'}));

        expect(dialog).toBeInTheDocument();

        fireEvent.click(within(dialog).getByRole('button', {name: 'Close'}));

        await waitFor(() => expect(dialog).not.toBeInTheDocument());
    });

    it('Tabs gives the chosen value', async () => {
        const {screen} = await renderView(
            `<Tabs onChange={setValue} tabs={[{label: 'Open', value: 'open'}, {label: 'Closed', value: 'closed'}]} value={value} />`,
            `'open'`
        );

        expect(screen.getByRole('tab', {name: 'Open'})).toHaveAttribute('aria-selected', 'true');

        fireEvent.click(screen.getByRole('tab', {name: 'Closed'}));

        await waitFor(() => expect(screen.getByRole('tab', {name: 'Closed'})).toHaveAttribute('aria-selected', 'true'));

        expect(screen.getByRole('tab', {name: 'Open'})).toHaveAttribute('aria-selected', 'false');
    });

    it('Stat and Spinner show their label', async () => {
        const {screen} = await renderView(`<Stat label="Total" value={0} /><Spinner /><Spinner label="Saving..." />`);

        expect(screen.getByText('Total').parentElement).toHaveTextContent('Total0');
        expect(screen.getByText('Loading…')).toBeInTheDocument();
        expect(screen.getByText('Saving…')).toBeInTheDocument();
    });

    describe('Chart', () => {
        const DATA = `[{month: 'Oct', total: 3}, {month: 'Nov', total: 5}]`;
        const GOOD_PROPS = `series={[{key: 'total', label: 'Total'}]} title="Good" type="bar" x="month"`;
        const SENTENCE = "This chart can't be shown";

        const readCharts = (root: HTMLElement) =>
            [...root.querySelectorAll('chart')].map((chart) => JSON.parse(chart.getAttribute('chart')!));

        const startChartApp = async (body: string, answer?: (call: CallMessageI) => unknown) => {
            const runtime = await createTestRuntime(answer);

            runtime.start(`
                import {StrictMode, Suspense, use, useState} from 'react';
                import {Chart, useSummary} from '@bytechef/app';

                ${body}
            `);

            await waitFor(() => expect(runtime.root).not.toBeEmptyDOMElement());

            const screen = within(runtime.root);

            const click = (name: string) => fireEvent.click(screen.getByRole('button', {name}));

            return {...runtime, click, readCharts: () => readCharts(runtime.root), screen};
        };

        const toAnswer = (keys: Record<string, unknown>[], isTruncated = false) => ({
            groups: keys.map(({total, ...groupKeys}) => ({keys: groupKeys, values: {total}})),
            isTruncated,
            timeZone: 'UTC',
        });

        it('sends one description and nothing for the same numbers', async () => {
            const {click, getErrors, getUiMessages, readCharts, root, screen} = await startChartApp(`
                export default function App() {
                    const [count, setCount] = useState(0);
                    const [title, setTitle] = useState('Good');

                    return (
                        <section>
                            <button onClick={() => setCount(count + 1)}>Again</button>
                            <button onClick={() => setTitle('Other')}>Rename</button>
                            <output>{count}</output>
                            <Chart data={${DATA}} ${GOOD_PROPS} title={title} />
                        </section>
                    );
                }
            `);

            const chart = root.querySelector('chart')!;

            expect(root.querySelectorAll('chart')).toHaveLength(1);
            expect(chart.getAttributeNames()).toEqual(['chart']);
            expect(chart.parentElement!.outerHTML).toMatch(/^<div class="app-chart"><chart /);
            expect(chart.parentElement!.childNodes).toHaveLength(1);
            expect(readCharts()).toEqual([
                {
                    categories: ['Oct', 'Nov'],
                    format: 'number',
                    series: [{color: 0, label: 'Total', values: [3, 5]}],
                    title: 'Good',
                    type: 'bar',
                },
            ]);

            click('Again');

            await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('1'));

            click('Rename');

            await waitFor(() => expect(readCharts()[0].title).toBe('Other'));

            const sentCharts = getUiMessages().flatMap(({operations}) =>
                operations.filter((operation) => operation[0] === 'attributes' && 'chart' in operation[2])
            );

            expect(sentCharts).toHaveLength(2);
            expect(getErrors()).toEqual([]);
        });

        it('describes the rows again only for other rows or options', async () => {
            const {click, readCharts, screen} = await startChartApp(`
                window.readCount = 0;

                const createRows = (total) => [{
                    cost: 7,
                    day: 'Monday',
                    get month() { window.readCount++; return 'Oct'; },
                    toJSON: () => ({total}),
                    total,
                }];

                const CHANGES = {
                    Again: {},
                    Column: {x: 'day'},
                    Format: {format: 'EUR'},
                    Label: {series: [{key: 'total', label: 'Sum'}]},
                    Number: {series: [{key: 'cost', label: 'Cost'}]},
                    Rows: {data: createRows(4)},
                    Split: {splitBy: 'day'},
                    Title: {title: 'Other'},
                    Type: {type: 'line'},
                };

                const ROWS = createRows(3);

                export default function App() {
                    const [change, setChange] = useState('none');

                    return (
                        <section>
                            {Object.keys(CHANGES).map((name) =>
                                <button key={name} onClick={() => setChange(name)}>{name}</button>)}
                            <output>{change}</output>
                            <Chart data={ROWS} ${GOOD_PROPS} {...CHANGES[change]} />
                        </section>
                    );
                }
            `);

            const getReadCount = () => (window as unknown as {readCount: number}).readCount;

            const readCount = getReadCount();
            const [chart] = readCharts();

            expect(readCount).toBeGreaterThan(0);

            click('Again');

            await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Again'));

            expect(getReadCount()).toBe(readCount);

            for (const [name, difference] of Object.entries({
                Column: {categories: ['Monday']},
                Format: {format: 'EUR'},
                Label: {series: [{color: 0, label: 'Sum', values: [3]}]},
                Number: {series: [{color: 0, label: 'Cost', values: [7]}]},
                Rows: {series: [{color: 0, label: 'Total', values: [4]}]},
                Split: {series: [{color: 0, label: 'Monday', values: [3]}]},
                Title: {title: 'Other'},
                Type: {type: 'line'},
            })) {
                click(name);

                await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent(name));

                expect(readCharts()).toEqual([{...chart, ...difference}]);

                click('Again');

                await waitFor(() => expect(readCharts()).toEqual([chart]));
            }
        });

        it.each([
            ['plain rows', '{}'],
            ['rows that refer to themselves', '{self: ROWS}'],
        ])('draws %s that were changed in place', async (name, extra) => {
            const {click, getUiMessages, readCharts, screen} = await startChartApp(`
                const ROWS = [];

                ROWS.push({month: 'Oct', total: 3, ...${extra}});

                export default function App() {
                    const [count, setCount] = useState(0);

                    const change = (changeRows) => {
                        changeRows();
                        setCount(count + 1);
                    };

                    return (
                        <section>
                            <button onClick={() => change(() => ROWS.push({month: 'Nov', total: 5}))}>Add</button>
                            <button onClick={() => change(() => { ROWS[0].total = 9; })}>Change</button>
                            <button onClick={() => change(() => undefined)}>Again</button>
                            <output>{count}</output>
                            <Chart data={ROWS} ${GOOD_PROPS} />
                        </section>
                    );
                }
            `);

            click('Add');

            await waitFor(() => expect(readCharts()[0]).toMatchObject({categories: ['Oct', 'Nov']}));

            click('Change');

            await waitFor(() => expect(readCharts()[0].series[0].values).toEqual([9, 5]));

            click('Again');

            await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('3'));

            const sentCharts = getUiMessages().flatMap(({operations}) =>
                operations.filter((operation) => operation[0] === 'attributes' && 'chart' in operation[2])
            );

            expect(sentCharts).toHaveLength(3);
        });

        it('says that groups are missing also in place of equal rows', async () => {
            const {click, readCharts, screen} = await startChartApp(
                `
                    const ROWS = [{customer: 'Ana', total: 2}];

                    export default function App() {
                        const [isOwn, setIsOwn] = useState(true);

                        const {groups} = useSummary('requests', {groupBy: 'customer', measures: {total: 'count'}});

                        const isEqual = JSON.stringify(groups) === JSON.stringify(ROWS);

                        return (
                            <section>
                                <button onClick={() => setIsOwn(false)}>Groups</button>
                                <output>{String(isEqual)}</output>
                                <Chart
                                    data={isOwn ? ROWS : groups}
                                    series={[{key: 'total'}]}
                                    title="Costs"
                                    type="bar"
                                    x="customer"
                                />
                            </section>
                        );
                    }
                `,
                () => toAnswer([{customer: 'Ana', total: 2}], true)
            );

            await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('true'));

            expect(readCharts()[0]).not.toHaveProperty('note');

            click('Groups');

            await waitFor(() => expect(readCharts()[0]).toHaveProperty('note'));
        });

        it('waits for rows before an empty list of series is a mistake', async () => {
            const {click, getErrors, readCharts} = await startChartApp(`
                export default function App() {
                    const [rows, setRows] = useState([]);

                    return (
                        <section>
                            <button onClick={() => setRows(${DATA})}>Load</button>
                            <Chart data={rows} series={[]} title="Costs" type="bar" x="month" />
                        </section>
                    );
                }
            `);

            expect(readCharts()).toEqual([{message: 'Nothing to show yet', title: 'Costs'}]);
            expect(getErrors()).toEqual([]);

            click('Load');

            await waitFor(() => expect(readCharts()).toEqual([{message: SENTENCE, title: 'Costs'}]));

            expect(getErrors()).toHaveLength(1);
        });

        it('draws a series with a label that is no text', async () => {
            const {getErrors, readCharts} = await startChartApp(`
                const CIRCLE = [];

                CIRCLE.push(CIRCLE);

                export default () =>
                    <Chart data={${DATA}} series={[{key: 'total', label: CIRCLE}]} title="Good" type="bar" x="month" />;
            `);

            expect(readCharts()[0].series).toEqual([{color: 0, label: 'total', values: [3, 5]}]);
            expect(getErrors()).toEqual([]);
        });

        it('reports a mistake that stays only once in an hour', async () => {
            const {click, getErrors, screen} = await startChartApp(`
                export default function App() {
                    const [count, setCount] = useState(0);

                    return (
                        <section>
                            <button onClick={() => setCount(count + 1)}>Again</button>
                            <output>{count}</output>
                            <Chart data={${DATA}} series={[{key: 'total'}]} type="bar" x="month" />
                        </section>
                    );
                }
            `);

            await waitFor(() => expect(getErrors()).toHaveLength(1));

            const startedAt = performance.now();

            vi.spyOn(performance, 'now').mockReturnValue(startedAt + 3_600_000);

            click('Again');

            await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('1'));
            await new Promise((resolve) => setTimeout(resolve));

            expect(getErrors()).toHaveLength(1);
        });

        it.each([
            ['no title', `data={${DATA}} series={[{key: 'total'}]} type="bar" x="month"`, "Add 'title'", ''],
            [
                'an element as title',
                `data={${DATA}} series={[{key: 'total'}]} title={<b>Costs</b>} type="bar" x="month"`,
                "Add 'title'",
                '',
            ],
            ['no series', `data={${DATA}} title="Costs" type="bar" x="month"`, 'Write the numbers to show', 'Costs'],
            ['no numbers', `series={[{key: 'total'}]} title="Costs" type="bar" x="month"`, "needs 'summary'", 'Costs'],
            [
                'an unknown column',
                `data={${DATA}} series={[{key: 'sum'}]} title="Costs" type="bar" x="month"`,
                "No row has the column 'sum'",
                'Costs',
            ],
        ])('shows a sentence for %s, reports it once and leaves the rest', async (name, props, message, title) => {
            const {click, getErrors, readCharts, screen} = await startChartApp(`
                export default function App() {
                    const [count, setCount] = useState(0);

                    return (
                        <StrictMode>
                            <button onClick={() => setCount(count + 1)}>Again</button>
                            <output>{count}</output>
                            <Chart ${props} />
                            <Chart ${props} />
                            <Chart data={${DATA}} ${GOOD_PROPS} />
                        </StrictMode>
                    );
                }
            `);

            const sentence = {message: SENTENCE, title};

            expect(readCharts()).toEqual([sentence, sentence, expect.objectContaining({title: 'Good', type: 'bar'})]);

            for (const count of ['1', '2']) {
                click('Again');

                await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent(count));
            }

            await waitFor(() => expect(getErrors()).toHaveLength(1));

            expect(getErrors()[0]).toMatchObject({message: expect.stringContaining(message), where: 'render'});
            expect(getErrors()[0].message).not.toContain('could not be made');
        });

        it('reports any other error with a text of its own', async () => {
            const {getErrors, readCharts} = await startChartApp(
                `
                    export default function App() {
                        const perMonth = useSummary('requests', {
                            groupBy: {column: 'created', unit: 'month'},
                            measures: {total: 'count'},
                        });

                        return (
                            <section>
                                <Chart series={[{key: 'total'}]} summary={perMonth} title="Months" type="bar" x="created" />
                                <Chart data={${DATA}} ${GOOD_PROPS} />
                            </section>
                        );
                    }
                `,
                () => toAnswer([{created: 'not a date', total: 1}])
            );

            await waitFor(() => expect(getErrors()).toHaveLength(1));

            expect(getErrors()[0]).toMatchObject({
                message: 'The chart could not be made: "not a date" is not a date such as 2026-12-01.',
                where: 'render',
            });
            expect(readCharts()).toEqual([
                {message: SENTENCE, title: 'Months'},
                expect.objectContaining({title: 'Good', type: 'bar'}),
            ]);
        });

        it.each([
            [
                'points',
                `data={Array.from({length: 501}, (_, index) => ({name: 'n' + index, total: 1}))} x="name"`,
                'This chart has too many points to show',
            ],
            [
                'series',
                `data={Array.from({length: 9}, (_, index) => ({day: 'a', name: 'n' + index, total: 1}))} splitBy="name"
                    x="day"`,
                'This chart has too many series to show',
            ],
        ])('reports too many %s', async (name, props, message) => {
            const {getErrors, readCharts} = await startChartApp(`
                export default () => <Chart ${props} series={[{key: 'total'}]} title="Many" type="bar" />;
            `);

            await waitFor(() => expect(getErrors()).toHaveLength(1));

            expect(getErrors()[0]).toMatchObject({message, where: 'render'});
            expect(readCharts()).toEqual([{message, title: 'Many'}]);
        });

        const CUT_OFF_PIE_MISTAKE =
            "A pie needs every group, and this summary was cut off. Raise 'limit', group by a column with fewer " +
            "values, or use type: 'bar'.";

        const CUSTOMERS_APP = `
            export default function App() {
                const customers = useSummary('requests', {groupBy: 'customer', measures: {total: 'count'}});

                return (
                    <section>
                        <button onClick={customers.reload}>Reload</button>
                        <output>{customers.groups.length}</output>
                        {['pie', 'pie', 'bar'].map((type, index) => (
                            <Chart key={index} series={[{key: 'total'}]} summary={customers} title={type} type={type}
                                x="customer" />
                        ))}
                    </section>
                );
            }
        `;

        it('reports a pie of cut-off groups once and draws the bars of the same summary', async () => {
            const {getErrors, readCharts} = await startChartApp(CUSTOMERS_APP, () =>
                toAnswer([{customer: 'Acme', total: 3}], true)
            );

            await waitFor(() => expect(getErrors()).toHaveLength(1));

            expect(getErrors()[0]).toMatchObject({message: CUT_OFF_PIE_MISTAKE, where: 'render'});

            const sentence = {message: 'Not all groups are shown', title: 'pie'};

            expect(readCharts()).toEqual([
                sentence,
                sentence,
                expect.objectContaining({note: 'Not all groups are shown', type: 'bar'}),
            ]);
        });

        it('reports a pie that is cut off because the data grew once, and the app goes on', async () => {
            let count = 0;

            const {click, getErrors, readCharts, screen} = await startChartApp(CUSTOMERS_APP, () => {
                count++;

                return toAnswer(
                    Array.from({length: count}, (_, index) => ({customer: `Customer ${index}`, total: 1})),
                    count > 1
                );
            });

            await waitFor(() => expect(readCharts()[0]).toHaveProperty('type', 'pie'));

            expect(getErrors()).toEqual([]);

            for (const groupCount of ['2', '3', '4']) {
                click('Reload');

                await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent(groupCount));
            }

            await waitFor(() => expect(getErrors()).toHaveLength(1));

            expect(getErrors()[0].message).toBe(CUT_OFF_PIE_MISTAKE);
            expect(readCharts()[0]).toEqual({message: 'Not all groups are shown', title: 'pie'});
            expect(readCharts()[2].categories).toHaveLength(4);
        });

        it('keeps the colors of a chart on the page while other charts show 1,040 more values', async () => {
            const {click, getErrors, readCharts} = await startChartApp(`
                const STATUSES = [{name: 'open', total: 3}, {name: 'closed', total: 2}];

                const Customers = ({first}) => {
                    const customers = Array.from({length: 8}, (_, index) => ({name: 'c' + (first + index), total: 1}));

                    return <Chart data={customers} series={[{key: 'total'}]} title="Customers" type="pie" x="name" />;
                };

                export default function App() {
                    const [areShown, setAreShown] = useState(false);
                    const [statuses, setStatuses] = useState(STATUSES);

                    return (
                        <section>
                            <button onClick={() => setAreShown(true)}>Customers</button>
                            <button onClick={() => setStatuses(STATUSES.slice(1))}>Closed</button>
                            <Chart data={statuses} series={[{key: 'total'}]} title="Statuses" type="pie" x="name" />
                            {areShown &&
                                Array.from({length: 130}, (_, index) => <Customers first={index * 8} key={index} />)}
                        </section>
                    );
                }
            `);

            expect(readCharts()[0].series.map(({color}: {color: number}) => color)).toEqual([0, 1]);

            click('Customers');

            await waitFor(() => expect(readCharts()).toHaveLength(131));

            click('Closed');

            await waitFor(() => expect(readCharts()[0].series).toHaveLength(1));

            expect(readCharts()[0].series[0].color).toBe(1);
            expect(getErrors()).toEqual([]);
        });

        const SELECTION_APP = `
            export default function App() {
                const [name, setName] = useState('requests');
                const [status, setStatus] = useState('open');

                const summary = useSummary(name, {
                    filter: {status}, groupBy: 'customer', measures: {total: 'count'},
                });

                return (
                    <section>
                        <button onClick={() => setStatus('closed')}>Closed</button>
                        <button onClick={() => setName('orders')}>Orders</button>
                        <button onClick={() => setStatus('new')}>New</button>
                        <button onClick={summary.reload}>Reload</button>
                        <Chart series={[{key: 'total'}]} summary={summary} title={name + ' ' + status} type="bar"
                            x="customer" />
                    </section>
                );
            }
        `;

        const startSelectionApp = async () => {
            const waitingAnswers: ((answer: unknown) => void)[] = [];

            const runtime = await startChartApp(
                SELECTION_APP,
                () => new Promise((resolve) => void waitingAnswers.push(resolve))
            );

            const answerNext = async (answer: unknown) => {
                await waitFor(() => expect(waitingAnswers).toHaveLength(1));

                waitingAnswers.splice(0).forEach((resolve) => resolve(answer));
            };

            return {...runtime, answerNext};
        };

        it.each([
            ['filter', 'Closed', 'requests closed'],
            ['table', 'Orders', 'orders open'],
        ])('keeps the drawn chart while another %s loads', async (name, button, title) => {
            const {answerNext, click, getErrors, readCharts} = await startSelectionApp();

            expect(readCharts()).toEqual([{message: 'Loading\u2026', title: 'requests open'}]);

            await answerNext(toAnswer([{customer: 'Ana', total: 2}]));

            await waitFor(() => expect(readCharts()[0]).toMatchObject({categories: ['Ana'], title: 'requests open'}));

            click(button);

            await waitFor(() =>
                expect(readCharts()[0]).toMatchObject({
                    categories: ['Ana'],
                    note: 'Loading\u2026',
                    title: 'requests open',
                    type: 'bar',
                })
            );

            await answerNext(toAnswer([{customer: 'Bo', total: 4}]));

            await waitFor(() => expect(readCharts()[0]).toMatchObject({categories: ['Bo'], title}));

            expect(readCharts()[0]).not.toHaveProperty('note');
            expect(getErrors()).toEqual([]);
        });

        it('says that a summary loads in place of rows, and shows rows at once in place of a summary', async () => {
            const waitingAnswers: ((answer: unknown) => void)[] = [];

            const {click, getErrors, readCharts} = await startChartApp(
                `
                    export default function App() {
                        const [name, setName] = useState('');

                        const summary = useSummary(name || 'none', {groupBy: 'customer', measures: {total: 'count'}});

                        const props = name ? {summary, x: 'customer'} : {data: ${DATA}, x: 'month'};

                        return (
                            <section>
                                <button onClick={() => setName('requests')}>Requests</button>
                                <button onClick={() => setName('orders')}>Orders</button>
                                <button onClick={() => setName('')}>Rows</button>
                                <Chart {...props} series={[{key: 'total'}]} title={name || 'rows'} type="bar" />
                            </section>
                        );
                    }
                `,
                ({key}) => (key === 'none' ? toAnswer([]) : new Promise((resolve) => void waitingAnswers.push(resolve)))
            );

            const drawnRows = expect.objectContaining({categories: ['Oct', 'Nov'], title: 'rows'});

            expect(readCharts()).toEqual([drawnRows]);

            click('Requests');

            await waitFor(() => expect(readCharts()).toEqual([{message: 'Loading\u2026', title: 'requests'}]));

            await waitFor(() => expect(waitingAnswers).toHaveLength(1));

            waitingAnswers[0](toAnswer([{customer: 'Ana', total: 2}]));

            await waitFor(() => expect(readCharts()[0]).toMatchObject({categories: ['Ana'], title: 'requests'}));

            click('Orders');

            await waitFor(() =>
                expect(readCharts()[0]).toMatchObject({
                    categories: ['Ana'],
                    note: 'Loading\u2026',
                    title: 'requests',
                })
            );

            click('Rows');

            await waitFor(() => expect(readCharts()).toEqual([drawnRows]));

            expect(readCharts()[0]).not.toHaveProperty('note');
            expect(getErrors()).toEqual([]);
        });

        it('shows the numbers of a reload, and its error beside the old ones', async () => {
            const {answerNext, click, readCharts} = await startSelectionApp();

            await answerNext(toAnswer([{customer: 'Ana', total: 2}]));

            await waitFor(() => expect(readCharts()[0]).toHaveProperty('type'));

            click('Reload');

            await answerNext(toAnswer([{customer: 'Bo', total: 4}]));

            await waitFor(() => expect(readCharts()[0]).toMatchObject({categories: ['Bo']}));

            expect(readCharts()[0]).not.toHaveProperty('note');

            click('Reload');

            await answerNext(null);

            await waitFor(() =>
                expect(readCharts()[0]).toMatchObject({
                    categories: ['Bo'],
                    note: 'The server sent an answer the app cannot read.',
                })
            );
        });

        it('forgets the chart of another table after an error', async () => {
            const {answerNext, click, getErrors, readCharts} = await startSelectionApp();

            await answerNext(toAnswer([{customer: 'Ana', total: 2}]));

            await waitFor(() => expect(readCharts()[0]).toHaveProperty('type'));

            click('Orders');

            await waitFor(() => expect(readCharts()[0]).toHaveProperty('note'));

            await answerNext(null);

            await waitFor(() =>
                expect(readCharts()).toEqual([
                    {message: 'The server sent an answer the app cannot read.', title: 'orders open'},
                ])
            );

            click('New');

            await waitFor(() => expect(readCharts()).toEqual([{message: 'Loading\u2026', title: 'orders new'}]));

            await answerNext(toAnswer([]));

            await waitFor(() => expect(readCharts()).toEqual([{message: 'Nothing to show yet', title: 'orders new'}]));

            expect(getErrors()).toEqual([]);
        });

        it('hides its box while something beside it waits', async () => {
            const {click, getErrors, root, screen} = await startChartApp(`
                const promise = new Promise((resolve) => { window.resolveWaiting = resolve; });

                const Waiting = () => <i>{use(promise)}</i>;

                export default function App() {
                    const [isWaiting, setIsWaiting] = useState(false);

                    return (
                        <section>
                            <button onClick={() => setIsWaiting(true)}>Wait</button>
                            <Suspense fallback={<b>Waiting</b>}>
                                <Chart data={${DATA}} ${GOOD_PROPS} />
                                {isWaiting && <Waiting />}
                            </Suspense>
                        </section>
                    );
                }
            `);

            const chart = root.querySelector('chart')!;

            click('Wait');

            await screen.findByText('Waiting');

            expect(chart.parentElement).toHaveStyle({display: 'none'});
            expect(chart.getAttributeNames()).toEqual(['chart']);

            (window as unknown as {resolveWaiting: (text: string) => void}).resolveWaiting('Done');

            await screen.findByText('Done');

            expect(root.querySelector('chart')).toBe(chart);
            expect(chart.parentElement).not.toHaveStyle({display: 'none'});
            expect(getErrors()).toEqual([]);
        });

        it('keeps its error class to itself', async () => {
            const appModule = await import('../appModule');

            expect(appModule).toHaveProperty('Chart');
            expect(appModule).not.toHaveProperty('ChartMistakeError');
        });
    });

    describe('Link', () => {
        it('draws a link with its text or its address', async () => {
            const {screen} = await renderView(`
                <Link href="https://example.com/a">Read more</Link>
                <Link href="mailto:ana@example.com" />
            `);

            const link = screen.getByRole('link', {name: 'Read more'});

            expect(link.localName).toBe('a');
            expect(link).toHaveAttribute('linkAddress', 'https://example.com/a');
            expect(link).toHaveAttribute('tabIndex', '0');
            expect(link).toHaveClass('app-link');
            expect(link).not.toHaveAttribute('href');
            expect(screen.getByRole('link', {name: 'mailto:ana@example.com'})).toBeInTheDocument();
        });

        it('shows the number 0 as its text and its address for an empty text', async () => {
            const {screen} = await renderView(`
                <Link href="https://example.com/zero">{0}</Link>
                <Link href="https://example.com/empty">{''}</Link>
            `);

            expect(screen.getByRole('link', {name: '0'})).toHaveAttribute('linkAddress', 'https://example.com/zero');
            expect(screen.getByRole('link', {name: 'https://example.com/empty'})).toBeInTheDocument();
        });

        it.each([`''`, `'  '`, 'null', 'undefined', `'n/a'`, `'www.acme.com'`])(
            'draws only the text for the address %s',
            async (href) => {
                const {getErrors, root, screen} = await renderView(
                    `<Link href={${href}}>Website</Link><Link href={${href}} /><b onClick={() => setValue('x')}>Go</b>`
                );

                expect(screen.getByText('Website', {exact: false})).toBeInTheDocument();
                expect(root.querySelector('a')).toBeNull();

                fireEvent.click(screen.getByText('Go'));

                await waitFor(() => expect(root.querySelector('output')).toHaveTextContent('"x"'));

                expect(getErrors()).toEqual([]);
            }
        );

        it.each(['www.acme.com', '?', '.', '..', '...', '/', '//', '/ ', '#', '# 5', '? yes', '.5'])(
            'shows the address "%s" as text and reports nothing',
            async (address) => {
                const {getErrors, root} = await renderView(`<p><Link href="${address}" /></p>`);

                expect(root.querySelector('p')?.textContent).toBe(address);
                expect(root.querySelector('a')).toBeNull();
                expect(getErrors()).toEqual([]);
            }
        );

        it.each(['/requests', '#top', './a', '../a', '?page=2'])(
            'draws the text and reports the address %s once',
            async (address) => {
                const {getErrors, output, root, screen} = await startView(
                    `<p><Link href="${address}">Open</Link></p><b onClick={() => setValue(value + 'x')}>Again</b>`
                );

                expect(root.querySelector('p')).toHaveTextContent('Open');
                expect(root.querySelector('a')).toBeNull();

                await waitFor(() => expect(getErrors()).toHaveLength(1));

                expect(getErrors()[0]).toMatchObject({message: WRONG_ADDRESS_MESSAGE, where: 'render'});

                fireEvent.click(screen.getByText('Again'));

                await waitFor(() => expect(output).toHaveTextContent('"x"'));

                expect(getErrors()).toHaveLength(1);
            }
        );

        it('does not click the row of a table', async () => {
            const {output, screen} = await renderView(`
                <Table
                    columns={[
                        {key: 'name', title: 'Name'},
                        {key: 'site', render: (row) => <Link href={row.site}>Open</Link>, title: 'Site'},
                    ]}
                    onRowClick={(row) => setValue(value + row.name)}
                    rows={[{id: 1, name: 'Acme', site: 'https://example.com'}]}
                />
            `);

            fireEvent.click(screen.getByText('Open'));
            fireEvent.keyDown(screen.getByText('Open'), {key: 'Enter'});
            fireEvent.click(screen.getByText('Acme'));

            await waitFor(() => expect(output).toHaveTextContent(/^"Acme"$/));
        });
    });

    describe('DownloadButton', () => {
        const DOWNLOAD_VIEW = `
            <DownloadButton
                fileName="requests.csv"
                getContent={async () => {
                    setValue((count) => count + 1);

                    return {columns: ['item'], rows: [{item: 'Desk'}]};
                }}
            >
                Export
            </DownloadButton>
        `;

        it('sends one file for two quick clicks and works again after the answer', async () => {
            const {answerDownload, getDownloads, getErrors, output, screen} = await renderView(DOWNLOAD_VIEW, '0');

            const button = screen.getByRole('button', {name: 'Export'});

            expect(button).toHaveClass('app-secondary');
            expect(button).toBeEnabled();
            expect(button).not.toHaveAttribute('aria-busy');

            fireEvent.click(button);
            fireEvent.click(button);

            await waitFor(() => expect(button).toHaveAttribute('aria-disabled', 'true'));

            expect(button).toHaveAttribute('aria-busy', 'true');
            expect(button).toBeEnabled();

            await waitFor(() => expect(getDownloads()).toHaveLength(1));

            expect(getDownloads()[0]).toMatchObject({
                columns: ['item'],
                fileName: 'requests.csv',
                rows: [['Desk']],
            });
            expect(output).toHaveTextContent('1');

            answerDownload();

            await waitFor(() => expect(button).not.toHaveAttribute('aria-disabled'));

            expect(button).not.toHaveAttribute('aria-busy');
            expect(getDownloads()).toHaveLength(1);

            fireEvent.click(button);

            await waitFor(() => expect(getDownloads()).toHaveLength(2));

            expect(output).toHaveTextContent('2');
            expect(screen.queryByRole('alert')).toBeNull();
            expect(getErrors()).toEqual([]);
        });

        it('keeps the focus and ignores clicks while it prepares', async () => {
            const {answerDownload, getDownloads, output, screen} = await renderView(DOWNLOAD_VIEW, '0');

            const button = screen.getByRole('button', {name: 'Export'});

            button.focus();

            fireEvent.click(button);

            await waitFor(() => expect(getDownloads()).toHaveLength(1));

            expect(button).toHaveFocus();

            fireEvent.click(button);

            answerDownload();

            await waitFor(() => expect(button).not.toHaveAttribute('aria-disabled'));

            expect(button).toHaveFocus();
            expect(getDownloads()).toHaveLength(1);
            expect(output).toHaveTextContent('1');
        });

        it('takes a variant and stays disabled', async () => {
            const {screen} = await renderView(
                `<DownloadButton disabled fileName="a.txt" getContent={() => ({text: 'a'})} variant="ghost">
                    Export
                </DownloadButton>`
            );

            expect(screen.getByRole('button', {name: 'Export'})).toBeDisabled();
            expect(screen.getByRole('button', {name: 'Export'})).toHaveClass('app-ghost');
        });

        it('shows why the viewer refused the file until the next click', async () => {
            const {answerDownload, getDownloads, getErrors, screen} = await renderView(DOWNLOAD_VIEW, '0');

            const button = screen.getByRole('button', {name: 'Export'});

            fireEvent.click(button);

            await waitFor(() => expect(getDownloads()).toHaveLength(1));

            answerDownload('Too many files');

            await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Too many files'));

            expect(button).toBeEnabled();
            expect(getErrors()).toEqual([]);

            fireEvent.click(button);

            await waitFor(() => expect(screen.queryByRole('alert')).toBeNull());
        });

        it.each([
            ['throws', `() => { throw new Error('No rows'); }`, 'No rows'],
            ['rejects', `() => Promise.reject(new Error('No rows'))`, 'No rows'],
            ['gives something else', `() => 5`, 'getContent must return {rows, columns} or {text}.'],
        ])('shows and reports the error when getContent %s', async (name, getContent, message) => {
            const {getDownloads, getErrors, screen} = await renderView(
                `<DownloadButton fileName="a.csv" getContent={${getContent}}>Export</DownloadButton>`
            );

            fireEvent.click(screen.getByRole('button', {name: 'Export'}));

            await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent(message));

            expect(screen.getByRole('button', {name: 'Export'})).toBeEnabled();
            expect(getErrors()).toHaveLength(1);
            expect(getErrors()[0]).toMatchObject({message, where: 'event'});
            expect(getDownloads()).toEqual([]);
        });
    });
});
