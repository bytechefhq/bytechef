import {fireEvent, waitFor, within} from '@testing-library/dom';
import {afterEach, describe, expect, it} from 'vitest';

import {createTestRuntime, stopTestRuntime} from './testRuntime';

import type {DownloadMessageType} from '../protocol';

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
