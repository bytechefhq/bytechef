import {fireEvent, waitFor} from '@testing-library/dom';
import {afterEach, describe, expect, it, vi} from 'vitest';

import * as appModule from '../../worker/appModule';
import {readFixture, stopTestRuntime} from '../../worker/tests/testRuntime';
import {installTestResizeObserver} from '../charts/tests/testResizeObserver';
import {startFrameRuntime} from './testFrameRuntime';

const COMPONENTS_APP = `
import {useRef, useState} from 'react';
import {
    Alert, AppIcon, Badge, Button, Card, Chart, Chat, Checkbox, Columns, Dialog, DownloadButton, FileButton, FileInput, Form,
    Input, Link, LinkSelect, Page, Picture, Row, Select, Spinner, Stack, Stat, Table, Tabs, Textarea
} from '@bytechef/app';

const MONTHS = [{cost: 30.5, month: 'Oct', total: 3}, {cost: 20, month: 'Nov', total: 5}];
const FILE = {id: 9, isPicture: true, name: 'desk.jpg', size: 81234, type: 'image/jpeg'};

export default function App() {
    const [isOpen, setIsOpen] = useState(true);
    const [tab, setTab] = useState('a');
    const [text, setText] = useState('');
    const inputRef = useRef(null);

    return (
        <Page title={<><AppIcon size="medium" /> Everything</>} description="All parts"
            actions={<Button variant="secondary">New</Button>}>
            <Tabs tabs={[{label: 'First', value: 'a'}, {label: 'Second', value: 'b'}]} value={tab} onChange={setTab} />
            <p>tab {tab}</p>
            <Card title="Form" actions={<Badge tone="success">ok</Badge>}>
                <Form onSubmit={() => setText('sent')}>
                    <Input ref={inputRef} label="Item" hint="What" error="Wrong" required value={text}
                        onChange={(event) => setText(event.target.value.toUpperCase())} placeholder="Item" />
                    <Input label="Amount" type="number" min={0} max={10} step="0.5" defaultValue={4} readOnly />
                    <Input label="Day" type="date" min="2026-01-01" max="2026-12-31" defaultValue="2026-12-16" />
                    <Input label="Hour" type="datetime-local" defaultValue="2026-12-16T10:00" />
                    <Input label="Mail" type="email" maxLength={50} minLength={3} inputMode="email" name="mail" />
                    <Textarea label="Notes" rows={4} defaultValue="Some" disabled />
                    <Select label="Kind" options={['a', {label: 'Bee', value: 2}]} placeholder="Choose" value="2"
                        onChange={() => undefined} />
                    <Checkbox label="Agree" checked onChange={() => undefined} />
                    <LinkSelect tableKey="requests" column="customer" label="Customer" hint="Who" error="Unknown"
                        required value={{id: 3, label: 'smith', values: {}}} onChange={() => undefined} />
                    <LinkSelect tableKey="requests" column="owner" label="Owner" disabled value={null}
                        onChange={() => undefined} />
                    <FileInput tableKey="requests" column="photo" label="Photo" hint="Small" error="Blurred" pictures
                        required value={FILE} onChange={() => undefined} />
                    <FileInput tableKey="requests" column="manual" label="Manual" disabled value={null}
                        onChange={() => undefined} />
                    <Button type="submit">Send</Button>
                </Form>
            </Card>
            <Columns count={3}><Stat label="Total" value={5} /><Spinner /></Columns>
            <Columns>
                <Card title="Bars"><Chart type="bar" title="Costs" format="EUR" data={MONTHS} x="month"
                    series={[{key: 'cost', label: 'Cost'}]} /></Card>
                <Chart type="line" title="Trend" data={MONTHS} x="month"
                    series={[{key: 'cost', label: 'Cost'}, {key: 'total', label: 'Count'}]} />
                <Chart type="pie" title="Shares" data={MONTHS} x="month" series={[{key: 'total'}]} />
            </Columns>
            <Stack gap={4}><Alert tone="error" title="Bad">Broken</Alert><Alert>Fine</Alert></Stack>
            <Row gap={8}><Badge>n</Badge><Badge tone="info">i</Badge><Badge tone="warning">w</Badge></Row>
            <Table columns={[{align: 'right', key: 'name', title: 'Name'},
                {key: 'site', render: (row) => <Link href={row.site}>Site</Link>, title: 'Site'}]}
                rows={[{id: 1, name: 'Row one', site: 'https://example.com/one'}]} onRowClick={() => setText('row')} />
            <DownloadButton fileName="a.txt" getContent={() => { throw new Error('No text'); }}>Export</DownloadButton>
            <Picture tableKey="requests" column="photo" rowId={1} file={FILE} alt="A desk" size="small" />
            <FileButton tableKey="requests" column="photo" rowId={1}>Save the photo</FileButton>
            <Table columns={[]} rows={[]} empty="No rows" />
            <Chat agent="helper" />
            <Button variant="danger" onClick={() => inputRef.current.focus()}>Focus</Button>
            <Button variant="ghost" disabled>Off</Button>
            <Dialog open={isOpen} title="Question" onClose={() => setIsOpen(false)} actions={<Button>Yes</Button>}>
                Sure?
            </Dialog>
        </Page>
    );
}
`;

const ELEMENTS_APP = `
export default function App() {
    return (
        <main>
            <header><h1>1</h1><h2>2</h2><h3>3</h3><h4>4</h4><h5>5</h5><h6>6</h6></header>
            <nav aria-label="Steps"><ol><li aria-current="step">One</li></ol><ul><li>Two</li></ul></nav>
            <section><article><aside><p>Text <strong>a</strong> <em>b</em> <small>c</small> <b>d</b> <i>e</i> <u>f</u>
                <s>g</s> <mark>h</mark> <code>i</code> <sub>j</sub> <sup>k</sup> <abbr title="Long">l</abbr> <br />
                <kbd>m</kbd> <del>n</del> <ins>o</ins> <q>p</q> <cite>q</cite> <samp>r</samp>
                <time dateTime="2026-12-16">today</time></p></aside></article></section>
            <hr /><pre>pre</pre><blockquote>quote</blockquote><address>Street 1</address>
            <dl><dt>Term</dt><dd>Meaning</dd></dl>
            <details open><summary>More</summary>Hidden</details>
            <figure><figcaption>Caption</figcaption></figure>
            <a onClick={() => undefined}>Link</a>
            <table><caption>All</caption><colgroup><col /></colgroup>
                <thead><tr><th scope="col" colSpan={2}>H</th></tr></thead>
                <tbody><tr><td rowSpan={2}>B</td></tr></tbody><tfoot><tr><td>F</td></tr></tfoot></table>
            <form onSubmit={() => undefined}>
                <fieldset disabled><legend>Group</legend>
                    <label htmlFor="x">X</label><input id="x" name="x" type="radio" value="1" />
                    <input type="range" min="0" max="5" /><input type="color" /><input type="search" />
                    <input type="time" /><input type="tel" /><input type="url" /><input type="month" />
                </fieldset>
                <select multiple defaultValue={['a']}><optgroup label="G"><option value="a">A</option></optgroup></select>
                <textarea cols={20} rows={2} /><progress max={10} value={4} /><output>7</output>
                <button type="button" aria-pressed={false} title="T" tabIndex={0}>B</button>
            </form>
            <div role="group" lang="en" dir="ltr" hidden style={{
                alignItems: 'center', background: '#fff', border: '1px solid #ddd', borderRadius: 8, color: 'tomato',
                display: 'flex', flexDirection: 'column', fontSize: 13, fontWeight: 600, gap: 8, height: '100%',
                justifyContent: 'space-between', margin: '0 auto', maxWidth: 400, overflow: 'hidden', padding: '8px 12px',
                textAlign: 'center', whiteSpace: 'nowrap', width: '50%'
            }} />
            <footer><span>End</span></footer>
        </main>
    );
}
`;

const TABLE_APP = `
import {Page, Table, useTable} from '@bytechef/app';

export default function App() {
    const {rows} = useTable('rows', {limit: 200});

    return (
        <Page title="Rows">
            <Table rows={rows} columns={Array.from({length: 10}, (_, index) => ({key: 'c' + index, title: 'C' + index}))} />
        </Page>
    );
}
`;

const EDIT_APP = `
import {useState} from 'react';
import {Button, Dialog, Page, Table, Textarea, useTable} from '@bytechef/app';

export default function App() {
    const {rows, update} = useTable('rows', {limit: 200});
    const [row, setRow] = useState(null);

    return (
        <Page title="Rows">
            <Table rows={rows} columns={Array.from({length: 10}, (_, index) => ({key: 'c' + index, title: 'C' + index}))}
                onRowClick={setRow} />
            <Dialog open={row !== null} title="Edit" onClose={() => setRow(null)}
                actions={<Button onClick={() => update(row.id, {note: row.note})}>Save</Button>}>
                <Textarea label="Note" value={row ? row.note : ''}
                    onChange={(event) => setRow({...row, note: event.target.value})} />
            </Dialog>
        </Page>
    );
}
`;

const FILTER_APP = `
import {useState} from 'react';
import {Input, Page, Table} from '@bytechef/app';

const ROWS = Array.from({length: 300}, (_, index) => ({
    id: index,
    ...Object.fromEntries(Array.from({length: 5}, (_, column) => ['c' + column, index + ' ' + column + ' ' + 'text '.repeat(50)])),
}));

export default function App() {
    const [filter, setFilter] = useState('');

    return (
        <Page title="Rows">
            <Input label="Filter" value={filter} onChange={(event) => setFilter(event.target.value)} />
            <Table rows={ROWS.filter((row) => String(row.id).includes(filter))}
                columns={Array.from({length: 5}, (_, index) => ({key: 'c' + index, title: 'C' + index}))} />
        </Page>
    );
}
`;

const FIELD_APP = `
import {useState} from 'react';
import {Button, Page, useTable} from '@bytechef/app';

const LONG = 't'.repeat(40000);
const FULL = 'f'.repeat(99999);

export default function App() {
    const {insert} = useTable('rows');
    const [note, setNote] = useState('');
    const [choice, setChoice] = useState('');
    const [full, setFull] = useState(FULL);

    return (
        <Page title="Fields">
            <textarea aria-label="Note" onChange={(event) => setNote(event.target.value)}>{LONG}</textarea>
            <textarea aria-label="Locked">{LONG}{LONG}{LONG}</textarea>
            <textarea aria-label="Full" value={full} onChange={(event) => setFull(event.target.value)} />
            <select aria-label="Choice" onChange={(event) => setChoice(event.target.value)}>
                {['a', 'b', 'c', 'd'].map((letter) =>
                    <option key={letter} style={{display: 'inline'}}>{letter.repeat(9000)}</option>)}
            </select>
            <Button onClick={() => insert({choice, full, note})}>Save</Button>
        </Page>
    );
}
`;

const BOXES_APP = `
import {Badge, Card, Page, Row, Stack} from '@bytechef/app';

const list = (count) => Array.from({length: count}, (_, index) => index);

export default function App() {
    return (
        <Page title="Boxes">
            <Stack>{list(500).map((index) => <span key={index}>{'\\u4e2d'.repeat(73)}</span>)}</Stack>
            <Row>{list(1500).map((index) => <Badge key={index}>{'customer-order-number-' + index}</Badge>)}</Row>
            <div>{list(800).map((index) => <Badge key={index}>{'customer-order-number-in-a-block-' + index}</Badge>)}</div>
            <div style={{display: 'grid', gridTemplateColumns: 'repeat(5, 1fr)'}}>
                {list(1500).map((index) => <span key={index}>{'ana.kovac' + index + '@example.com'}</span>)}
            </div>
        </Page>
    );
}
`;

vi.mock('../personEvents', () => ({isPersonEvent: () => true}));

describe('the renderer with the runtime of the worker', () => {
    afterEach(async () => {
        await stopTestRuntime();

        vi.unstubAllGlobals();
    });

    it('names each open dialog after its title, plain or mixed', async () => {
        const {getErrors, refusals, root, screen} = await startFrameRuntime(
            `
            import {AppIcon, Dialog} from '@bytechef/app';

            export default function App() {
                return (
                    <main>
                        <Dialog open title="New request">First</Dialog>
                        <Dialog open title={<><AppIcon /> Change <em>chair</em> {3}</>}>Second</Dialog>
                    </main>
                );
            }
            `,
            undefined,
            true
        );

        expect(screen.getByRole('dialog', {name: /^New request$/})).toHaveTextContent('First');
        expect(screen.getByRole('dialog', {name: /^Change chair 3$/})).toHaveTextContent('Second');
        expect(new Set([...root.querySelectorAll('h2')].map(({id}) => id)).size).toBe(2);
        expect([...getErrors(), ...refusals]).toEqual([]);
    });

    it('draws every component and refuses nothing', async () => {
        vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(true);

        installTestResizeObserver(600);

        for (const name of Object.keys(appModule).filter((exportName) => /^[A-Z]/.test(exportName))) {
            expect(COMPONENTS_APP).toContain(`<${name}`);
        }

        const {getErrors, openedAddresses, refusals, root, screen} = await startFrameRuntime(
            COMPONENTS_APP,
            () => ({
                isTruncated: true,
                options: [{id: 3, label: 'smith', values: {}}],
            }),
            true
        );

        const title = screen.getByRole('heading', {name: 'Everything'});

        expect(title.querySelector('.icon')).toHaveClass('icon-medium');

        expect(screen.getByRole('dialog', {name: 'Question'})).toHaveClass('app-dialog');
        expect(screen.getByLabelText('Kind')).toHaveValue('2');
        expect(screen.getByLabelText('Agree')).toBeChecked();
        expect(screen.getByRole('combobox', {name: 'Customer'})).toHaveValue('3');

        const searches = await screen.findAllByRole<HTMLInputElement>('searchbox', {name: 'Search'});

        expect(searches.map(({form}) => form)).toEqual([null, null]);
        expect(searches[1]).toBeDisabled();
        expect(screen.getByRole('group', {name: 'Photo'})).toHaveTextContent('desk.jpg, 79 KB');
        expect(screen.getByLabelText('Manual Choose a file')).toBeDisabled();
        expect(screen.getByRole('img', {name: 'A desk'})).toBeInTheDocument();
        expect(screen.getByLabelText('Amount')).toHaveValue(4);
        expect(screen.getByLabelText('Day')).toHaveValue('2026-12-16');
        expect(screen.getByText('Total').parentElement!.parentElement).toHaveStyle({
            gridTemplateColumns: 'repeat(3, minmax(0, 1fr))',
        });

        const charts = ['Costs', 'Trend', 'Shares'].map((name) => screen.getByRole('group', {name}));

        expect(charts.map((chart) => chart.querySelectorAll('svg path, svg rect, svg circle').length > 0)).toEqual([
            true,
            true,
            true,
        ]);
        expect(charts.map((chart) => chart.querySelectorAll('tbody tr').length)).toEqual([2, 2, 2]);
        expect(charts[0].querySelector('tbody')).toHaveTextContent(/Oct.*30\.50.*Nov.*20\.00/);

        fireEvent.click(screen.getByRole('button', {name: 'Close'}));

        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());

        fireEvent.input(screen.getByLabelText('Item'), {target: {value: 'abc'}});

        await waitFor(() => expect(screen.getByLabelText('Item')).toHaveValue('ABC'));

        fireEvent.click(screen.getByRole('button', {name: 'Send'}));

        await waitFor(() => expect(screen.getByLabelText('Item')).toHaveValue('sent'));

        const link = screen.getByRole('link', {name: 'Site'});

        fireEvent.click(link);
        fireEvent.keyDown(link, {key: 'Enter'});
        fireEvent.click(screen.getByRole('button', {name: 'Export'}));

        await waitFor(() => expect(screen.getByText('No text')).toHaveAttribute('role', 'alert'));

        expect(openedAddresses).toEqual(['https://example.com/one', 'https://example.com/one']);
        expect(screen.getByLabelText('Item')).toHaveValue('sent');

        fireEvent.click(screen.getByText('Row one'));

        await waitFor(() => expect(screen.getByLabelText('Item')).toHaveValue('row'));

        fireEvent.click(screen.getByRole('tab', {name: 'Second'}));

        await screen.findByText('tab b');

        fireEvent.click(screen.getByRole('button', {name: 'Focus'}));

        await waitFor(() => expect(screen.getByLabelText('Item')).toHaveFocus());

        expect(root.querySelectorAll('[class]')).not.toHaveLength(0);
        expect(getErrors().map(({message}) => message)).toEqual(['No text']);
        expect(refusals).toEqual([]);
    });

    it('draws the plain elements of the guide and refuses nothing', async () => {
        const {getErrors, refusals, screen} = await startFrameRuntime(ELEMENTS_APP);

        expect(screen.getByText('End')).toBeInTheDocument();
        expect(screen.getByRole('progressbar', {hidden: true})).toHaveAttribute('value', '4');
        expect(getErrors()).toEqual([]);
        expect(refusals).toEqual([]);
    });

    it('draws the largest page of a table within the budgets', async () => {
        const rows = Array.from({length: 200}, (_, index) => ({
            id: index + 1,
            ...Object.fromEntries(
                Array.from({length: 10}, (_, column) => [`c${column}`, `${index} ${column} ${'text '.repeat(20)}`])
            ),
        }));

        const {refusals, root, screen} = await startFrameRuntime(TABLE_APP, () => ({rows, total: 200}));

        await screen.findByText(/^199 9/, {}, {timeout: 10_000});

        expect(root.querySelectorAll('td')).toHaveLength(2000);
        expect(refusals).toEqual([]);
    });

    const createRows = (text: string) =>
        Array.from({length: 200}, (_, index) => ({
            id: index + 1,
            note: 'n'.repeat(399),
            ...Object.fromEntries(
                Array.from({length: 10}, (_, column) => [`c${column}`, `${index} ${column} ${text}`])
            ),
        }));

    it('saves the whole value of a dialog over a full table, and one more character', async () => {
        const rows = createRows('text '.repeat(28));

        const {getCalls, refusals, screen} = await startFrameRuntime(EDIT_APP, ({method}) =>
            method === 'list' ? {rows, total: 200} : rows[0]
        );

        fireEvent.click(await screen.findByText(/^0 0/, {}, {timeout: 10_000}));

        const area = await screen.findByLabelText('Note', {}, {timeout: 10_000});

        expect(area).toHaveValue('n'.repeat(399));

        fireEvent.input(area, {target: {value: `${(area as HTMLTextAreaElement).value}x`}});

        await waitFor(() => expect(area).toHaveValue(`${'n'.repeat(399)}x`));

        fireEvent.click(screen.getByText('Save'));

        await waitFor(() =>
            expect(JSON.stringify(getCalls().filter(({method}) => method === 'update'))).toContain(
                `"${'n'.repeat(399)}x"`
            )
        );

        expect(refusals).toEqual([]);
    }, 30_000);

    it('keeps the value of long fields and saves what a person types', async () => {
        const {getCalls, refusals, screen} = await startFrameRuntime(FIELD_APP, ({method}) =>
            method === 'list' ? {rows: [], total: 0} : {id: 1}
        );

        const note = (await screen.findByLabelText('Note')) as HTMLTextAreaElement;

        expect(note.value === 't'.repeat(40_000)).toBe(true);
        expect(note.readOnly).toBe(false);

        const locked = screen.getByLabelText('Locked') as HTMLTextAreaElement;

        expect(locked.value === 't'.repeat(120_000)).toBe(true);
        expect(locked.readOnly).toBe(true);

        const choice = screen.getByLabelText('Choice') as HTMLSelectElement;

        expect([...choice.options].map(({value}) => value)).toEqual(
            ['a', 'b', 'c', 'd'].map((letter) => letter.repeat(9000))
        );

        fireEvent.input(note, {target: {value: `Z${note.value}`}});
        fireEvent.change(choice, {target: {value: 'd'.repeat(9000)}});

        const full = screen.getByLabelText('Full') as HTMLTextAreaElement;

        fireEvent.input(full, {target: {value: `${full.value}x`}});

        const insert = (data: string) =>
            fireEvent(
                full,
                new InputEvent('beforeinput', {bubbles: true, cancelable: true, data, inputType: 'insertText'})
            );

        expect(insert('y')).toBe(false);

        fireEvent.click(screen.getByText('Save'));

        await waitFor(() => expect(getCalls().filter(({method}) => method === 'insert')).toHaveLength(1));

        expect(JSON.stringify(getCalls().find(({method}) => method === 'insert'))).toContain(
            JSON.stringify({choice: 'd'.repeat(9000), full: `${'f'.repeat(99_999)}x`, note: `Z${'t'.repeat(40_000)}`})
        );
        expect(full.readOnly).toBe(false);
        expect(refusals.map((refusal) => refusal.kind === 'renderError' && refusal.op)).toEqual([
            'attributes',
            'input',
        ]);
    });

    it('draws many short texts in boxes of their own', async () => {
        const {refusals, root} = await startFrameRuntime(BOXES_APP);

        await waitFor(() => expect(root.querySelectorAll('span')).toHaveLength(4300), {timeout: 10_000});

        expect(root.textContent).not.toContain('too long');
        expect(refusals).toEqual([]);
    }, 30_000);

    it('fills every cell again after a filter', async () => {
        const {refusals, root, screen} = await startFrameRuntime(FILTER_APP);

        const readCells = () => [...root.querySelectorAll('td')].map((cell) => cell.textContent);

        await waitFor(() => expect(readCells()).toHaveLength(1500), {timeout: 10_000});

        const cells = readCells();

        expect(
            cells.every((text, index) => text === `${Math.floor(index / 5)} ${index % 5} ${'text '.repeat(50)}`)
        ).toBe(true);

        for (const [filter, count] of [
            ['1', 138 * 5],
            ['', 1500],
        ] as const) {
            fireEvent.input(screen.getByLabelText('Filter'), {target: {value: filter}});

            await waitFor(() => expect(readCells()).toHaveLength(count), {timeout: 10_000});
        }

        expect(readCells()).toEqual(cells);
        expect(refusals).toEqual([]);
    }, 30_000);

    it.each([
        ['Arabic', '\u0645\u0631\u062d\u0628\u0627 '],
        ['Hindi', '\u0928\u092e\u0938\u094d\u0924\u0947 '],
        ['Thai', '\u0e2a\u0e27\u0e31\u0e2a\u0e14\u0e35'],
    ])(
        'draws the largest page of a table in %s',
        async (name, word) => {
            const rows = createRows(word.repeat(15));

            const {refusals, root, screen} = await startFrameRuntime(TABLE_APP, () => ({rows, total: 200}));

            await screen.findByText(/^199 9/, {}, {timeout: 10_000});

            const cells = [...root.querySelectorAll('td')].map((cell) => cell.textContent);

            expect(cells).toEqual(
                rows.flatMap((row) => Object.entries(row).flatMap(([key, text]) => (/^c/.test(key) ? text : [])))
            );
            expect(refusals).toEqual([]);
        },
        30_000
    );

    it.each([
        ['expenses', 'Lunch'],
        ['leave', /\S/],
        ['onboarding', /details/],
        ['requests', 'Chair'],
        ['stock', 'Paper'],
        ['tasks', 'Book train'],
    ])('draws the generated app %s and refuses nothing', async (name, text) => {
        const row = {
            amount: 5,
            category: 'Food',
            createdAt: '2026-12-16T10:00:00Z',
            date: '2026-12-16',
            description: 'Lunch',
            done: false,
            id: 1,
            item: 'Chair',
            minimum: 3,
            name: 'Paper',
            quantity: 1,
            reason: 'Back',
            status: 'Waiting',
            title: 'Book train',
        };

        const {getErrors, refusals, root, screen} = await startFrameRuntime(readFixture(name), () => ({
            rows: [row, {...row, id: 2}],
            total: 2,
        }));

        await waitFor(() => expect(root.querySelector('h1')).not.toBeNull());
        await screen.findAllByText(text);

        expect(getErrors()).toEqual([]);
        expect(refusals).toEqual([]);
    });
});
