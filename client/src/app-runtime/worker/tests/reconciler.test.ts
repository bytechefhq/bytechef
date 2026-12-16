import {fireEvent, waitFor, within} from '@testing-library/dom';
import userEvent from '@testing-library/user-event';
import {afterEach, describe, expect, it} from 'vitest';

import {createTestRuntime, readFixture, stopTestRuntime} from './testRuntime';

import type {CallMessageI, OperationType} from '../protocol';

const REORDER_APP = `
import {useState} from 'react';

export default function App() {
    const [names, setNames] = useState(['Ana', 'Ben', 'Cleo']);

    return (
        <div>
            <ul>{names.map((name) => <li key={name}>{name}</li>)}</ul>
            <button onClick={() => setNames(['Cleo', 'Ana', 'Dora', 'Ben'])}>Shuffle</button>
            <button onClick={() => setNames(['Ben'])}>Shorten</button>
        </div>
    );
}`;

function createTaskServer() {
    const rows = [
        {done: false, id: 1, title: 'Book train'},
        {done: true, id: 2, title: 'Call bank'},
    ];

    return ({method, rowId, values}: CallMessageI) => {
        const index = rows.findIndex((row) => row.id === rowId);

        if (method === 'insert') {
            rows.push({done: false, id: rows.length + 10, title: String(values!.title)});
        } else if (method === 'update') {
            rows[index] = {...rows[index], ...values};
        } else if (method === 'delete') {
            rows.splice(index, 1);
        }

        return method === 'list' ? {rows, total: rows.length} : {};
    };
}

function getOperations(runtime: Awaited<ReturnType<typeof createTestRuntime>>) {
    return runtime.getUiMessages().flatMap(({operations}) => operations);
}

describe('reconciler', () => {
    afterEach(stopTestRuntime);

    it('sends create, attributes and append for a form with an input', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {Form, Input} from '@bytechef/app';

            export default () => <Form><Input label="Item" /></Form>;
        `);

        await within(runtime.root).findByLabelText('Item');

        const operations = getOperations(runtime);

        const inputId = operations.find(([name, , tag]) => name === 'create' && tag === 'input')![1];

        const inputOperations = operations.filter((operation) =>
            operation[0] === 'append' ? operation[2] === inputId : operation[1] === inputId
        );

        expect(inputOperations.map(([name]) => name)).toEqual(['create', 'attributes', 'append']);

        const formId = operations.find(([name, , tag]) => name === 'create' && tag === 'form')![1];

        expect(operations.at(-1)).toEqual(['append', 0, formId]);
    });

    it('testControlledInputKeepsCursor', async () => {
        const runtime = await createTestRuntime(createTaskServer());
        const user = userEvent.setup({delay: null});

        runtime.start(readFixture('tasks'));

        const screen = within(runtime.root);

        await screen.findByText('Call bank');

        await user.click(screen.getByRole('button', {name: 'Add'}));

        expect(screen.getByText('sent 0')).toBeInTheDocument();

        const taskInput = screen.getByLabelText<HTMLInputElement>('New task');

        runtime.holdUi();

        await user.type(taskInput, 'The quick brown fox jumps over it');

        expect(taskInput).toHaveValue('The quick brown fox jumps over it');

        runtime.releaseUi();

        expect(taskInput).toHaveValue('The quick brown fox jumps over it');

        runtime.holdUi();

        await user.type(taskInput, 'AB', {initialSelectionEnd: 4, initialSelectionStart: 4});

        runtime.releaseUi();

        expect(taskInput).toHaveValue('The ABquick brown fox jumps over it');
        expect(taskInput.selectionStart).toBe(6);

        await user.type(taskInput, '{Enter}');

        await screen.findByLabelText('The ABquick brown fox jumps over it');
        await waitFor(() => expect(taskInput).toHaveValue(''));

        expect(screen.getByText('sent 1')).toBeInTheDocument();

        await waitFor(() => expect(screen.getByLabelText('Upper')).toHaveFocus());

        await user.type(screen.getByLabelText('Upper'), 'abcdefg');

        await waitFor(() => expect(screen.getByLabelText('Upper')).toHaveValue('ABCDE'));

        await user.click(screen.getByLabelText('Book train'));

        await screen.findByText('1 open');

        const bankRow = screen.getByLabelText('Call bank').closest('tr')!;

        await user.click(within(bankRow).getByRole('button', {name: 'Delete'}));

        await waitFor(() => expect(screen.queryByText('Call bank')).not.toBeInTheDocument());

        expect(runtime.getErrors()).toEqual([]);
    });

    it('resets an input whose app refuses the typed text', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            export default () => <input aria-label="Fixed" onChange={() => undefined} value="same" />;
        `);

        const input = await within(runtime.root).findByLabelText('Fixed');

        fireEvent.input(input, {target: {value: 'other'}});

        await waitFor(() => expect(input).toHaveValue('same'));
    });

    it('moves the nodes of a list that reorders', async () => {
        const runtime = await createTestRuntime();

        runtime.start(REORDER_APP);

        const screen = within(runtime.root);

        const benItem = await screen.findByText('Ben');

        const getNames = () => screen.getAllByRole('listitem').map((item) => item.textContent);

        fireEvent.click(screen.getByText('Shuffle'));

        await waitFor(() => expect(getNames()).toEqual(['Cleo', 'Ana', 'Dora', 'Ben']));

        fireEvent.click(screen.getByText('Shorten'));

        await waitFor(() => expect(getNames()).toEqual(['Ben']));

        expect(screen.getByText('Ben')).toBe(benItem);
    });

    it('sends nothing but the change when an app renders again', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {useState} from 'react';

            export default function App() {
                const [count, setCount] = useState(0);

                return (
                    <div style={{color: 'red'}}>
                        <button onClick={() => setCount(count + 1)}>Add</button>
                        <p>{count}</p>
                    </div>
                );
            }
        `);

        fireEvent.click(await within(runtime.root).findByText('Add'));

        await within(runtime.root).findByText('1');

        const changes = getOperations(runtime).filter(([name]) => name === 'setText' || name === 'attributes');

        expect(changes.map(([name]) => name)).toEqual(['attributes', 'setText']);
    });

    it('sends only values that a message can carry', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            export default () => (
                <p
                    data-object={{nested: () => 1}}
                    data-symbol={Symbol('x')}
                    dangerouslySetInnerHTML={{__html: '<b>bold</b>'}}
                    hidden={false}
                    onClick={() => undefined}
                    style={{color: 'red', margin: 4, padding: () => 1, width: undefined}}
                    title="Text"
                >
                    Plain
                </p>
            );
        `);

        await within(runtime.root).findByText('Plain');

        const [, , attributes] = getOperations(runtime).find(([name]) => name === 'attributes') as Extract<
            OperationType,
            ['attributes', ...unknown[]]
        >;

        expect(attributes).toEqual({hidden: false, style: {color: 'red', margin: 4}, title: 'Text'});
        expect(runtime.getErrors()).toEqual([]);
    });

    it('runs cleanups and ignores events of a removed part', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {useEffect, useState} from 'react';

            function Child() {
                useEffect(() => () => { document.title = 'cleaned'; }, []);

                return <button onClick={() => { throw new Error('Must not run'); }}>Child</button>;
            }

            export default function App() {
                const [isOpen, setIsOpen] = useState(true);

                return <div>{isOpen && <Child />}<button onClick={() => setIsOpen(false)}>Close</button></div>;
            }
        `);

        const childButton = await within(runtime.root).findByText('Child');

        runtime.holdUi();

        fireEvent.click(within(runtime.root).getByText('Close'));
        fireEvent.click(childButton);

        runtime.releaseUi();

        await waitFor(() => expect(childButton).not.toBeInTheDocument());
        await waitFor(() => expect(document.title).toBe('cleaned'));

        expect(runtime.getErrors()).toEqual([]);
    });

    it('bubbles an event and stops where the app says so', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {useState} from 'react';

            export default function App() {
                const [names, setNames] = useState('');
                const add = (name) => () => setNames((previous) => previous + name);

                return (
                    <div onClick={add('outer ')}>
                        <p onClick={(event) => { event.stopPropagation(); add('inner ')(); }}><b>Stops</b></p>
                        <p onClick={add('middle ')}><b>Bubbles</b></p>
                        <output>{names}</output>
                    </div>
                );
            }
        `);

        const screen = within(runtime.root);

        fireEvent.click(await screen.findByText('Stops'));
        fireEvent.click(screen.getByText('Bubbles'));

        await screen.findByText('inner middle outer');
    });

    it('answers a click in the same turn, with the new screen and its acknowledgement in one message', async () => {
        const runtime = await createTestRuntime();

        runtime.start(readFixture('onboarding'));

        const screen = within(runtime.root);

        fireEvent.input(await screen.findByLabelText('First name'), {target: {value: 'Iva'}});
        fireEvent.input(screen.getByLabelText('Last name'), {target: {value: 'Babic'}});
        fireEvent.input(screen.getByLabelText('Work email'), {target: {value: 'iva@example.com'}});

        runtime.holdUi();

        fireEvent.click(screen.getByText('Next'));

        expect(screen.queryByLabelText('Laptop')).not.toBeInTheDocument();

        runtime.releaseUi();

        await screen.findByLabelText('Laptop');

        const laptopMessages = runtime
            .getUiMessages()
            .filter(({operations}) => operations.some(([name, , tag]) => name === 'create' && tag === 'select'));

        expect(laptopMessages).toHaveLength(1);
        expect(laptopMessages[0].acknowledgedSequence).toBeGreaterThan(3);
    });
});
