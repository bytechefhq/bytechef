import {fireEvent, waitFor, within} from '@testing-library/dom';
import {afterEach, describe, expect, it, vi} from 'vitest';

import * as appModule from '../../worker/appModule';
import {createTestRuntime, readFixture, stopTestRuntime} from '../../worker/tests/testRuntime';
import {listenToEvents} from '../events';
import {createRenderer} from '../renderer';

import type {CallMessageI, EventMessageI} from '../../worker/protocol';
import type {RendererMessageType} from '../frameProtocol';

const COMPONENTS_APP = `
import {useRef, useState} from 'react';
import {
    Alert, Badge, Button, Card, Checkbox, Columns, Dialog, Form, Input, Page, Row, Select, Spinner, Stack, Stat, Table,
    Tabs, Textarea
} from '@bytechef/app';

export default function App() {
    const [isOpen, setIsOpen] = useState(true);
    const [tab, setTab] = useState('a');
    const [text, setText] = useState('');
    const inputRef = useRef(null);

    return (
        <Page title="Everything" description="All parts" actions={<Button variant="secondary">New</Button>}>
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
                    <Button type="submit">Send</Button>
                </Form>
            </Card>
            <Columns count={3}><Stat label="Total" value={5} /><Spinner /></Columns>
            <Stack gap={4}><Alert tone="error" title="Bad">Broken</Alert><Alert>Fine</Alert></Stack>
            <Row gap={8}><Badge>n</Badge><Badge tone="info">i</Badge><Badge tone="warning">w</Badge></Row>
            <Table columns={[{align: 'right', key: 'name', title: 'Name'}]} rows={[{id: 1, name: 'Row one'}]}
                onRowClick={() => setText('row')} />
            <Table columns={[]} rows={[]} empty="No rows" />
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

describe('the renderer with the runtime of the worker', () => {
    afterEach(stopTestRuntime);

    const startRuntime = async (source: string, answer?: (call: CallMessageI) => unknown) => {
        const refusals: RendererMessageType[] = [];

        const runtime = await createTestRuntime(answer, (post) => {
            const root = document.createElement('div');

            document.body.appendChild(root);

            let sequence = 0;

            const renderer = createRenderer(root, (message) => refusals.push(message));

            listenToEvents(root, renderer, (message: EventMessageI) => {
                ({sequence} = message);

                post(message);
            });

            return {
                apply: renderer.apply,
                getCounts: () => ({known: 0, live: root.querySelectorAll('*').length}),
                getSequence: () => sequence,
                root,
            };
        });

        runtime.start(source);

        await waitFor(() => expect(runtime.root).not.toBeEmptyDOMElement());

        return {...runtime, refusals, screen: within(runtime.root)};
    };

    it('draws every component and refuses nothing', async () => {
        vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(true);

        for (const name of Object.keys(appModule).filter((exportName) => /^[A-Z]/.test(exportName))) {
            expect(COMPONENTS_APP).toContain(`<${name}`);
        }

        const {getErrors, refusals, root, screen} = await startRuntime(COMPONENTS_APP);

        expect(screen.getByRole('dialog', {name: 'Question'})).toHaveClass('app-dialog');
        expect(screen.getByLabelText('Kind')).toHaveValue('2');
        expect(screen.getByLabelText('Agree')).toBeChecked();
        expect(screen.getByLabelText('Amount')).toHaveValue(4);
        expect(screen.getByLabelText('Day')).toHaveValue('2026-12-16');
        expect(screen.getByText('Total').parentElement!.parentElement).toHaveStyle({
            gridTemplateColumns: 'repeat(3, minmax(0, 1fr))',
        });

        fireEvent.click(screen.getByRole('button', {name: 'Close'}));

        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());

        fireEvent.input(screen.getByLabelText('Item'), {target: {value: 'abc'}});

        await waitFor(() => expect(screen.getByLabelText('Item')).toHaveValue('ABC'));

        fireEvent.click(screen.getByRole('button', {name: 'Send'}));

        await waitFor(() => expect(screen.getByLabelText('Item')).toHaveValue('sent'));

        fireEvent.click(screen.getByText('Row one'));

        await waitFor(() => expect(screen.getByLabelText('Item')).toHaveValue('row'));

        fireEvent.click(screen.getByRole('tab', {name: 'Second'}));

        await screen.findByText('tab b');

        fireEvent.click(screen.getByRole('button', {name: 'Focus'}));

        await waitFor(() => expect(screen.getByLabelText('Item')).toHaveFocus());

        expect(root.querySelectorAll('[class]')).not.toHaveLength(0);
        expect(getErrors()).toEqual([]);
        expect(refusals).toEqual([]);
    });

    it('draws the plain elements of the guide and refuses nothing', async () => {
        const {getErrors, refusals, screen} = await startRuntime(ELEMENTS_APP);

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

        const {refusals, root, screen} = await startRuntime(TABLE_APP, () => ({rows, total: 200}));

        await screen.findByText(/^199 9/, {}, {timeout: 10_000});

        expect(root.querySelectorAll('td')).toHaveLength(2000);
        expect(refusals).toEqual([]);
    });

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

        const {getErrors, refusals, root, screen} = await startRuntime(readFixture(name), () => ({
            rows: [row, {...row, id: 2}],
            total: 2,
        }));

        await waitFor(() => expect(root.querySelector('h1')).not.toBeNull());
        await screen.findAllByText(text);

        expect(getErrors()).toEqual([]);
        expect(refusals).toEqual([]);
    });
});
