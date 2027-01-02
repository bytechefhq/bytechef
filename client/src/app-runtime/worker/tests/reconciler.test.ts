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

    it('hands the detail of a file event to onFile, through a disabled block too', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {createElement, useState} from 'react';

            export default function App() {
                const [detail, setDetail] = useState(null);

                return (
                    <fieldset disabled>
                        {createElement('filefield', {fileField: '{}', onFile: (event) => setDetail(event.detail)})}
                        <p>{JSON.stringify(detail)}</p>
                    </fieldset>
                );
            }
        `);

        await waitFor(() => expect(runtime.root.querySelector('p')).toHaveTextContent('null'));

        const operations = getOperations(runtime);

        const nodeId = operations.find(([name, , tag]) => name === 'create' && tag === 'filefield')![1];

        expect(operations).toContainEqual(['attributes', nodeId, {fileField: '{}'}]);

        const detail = {choice: 1, name: 'a.txt', state: 'preparing'} as const;

        runtime.receiveMessage({
            detail,
            kind: 'event',
            nodeId,
            sequence: 1,
            target: {},
            type: 'file',
            version: 1,
        });

        await waitFor(() => expect(runtime.root.querySelector('p')).toHaveTextContent(JSON.stringify(detail)));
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

    it('shows updates of useTransition and useDeferredValue', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {useDeferredValue, useState, useTransition} from 'react';

            export default function App() {
                const [count, setCount] = useState(0);
                const [isPending, startTransition] = useTransition();
                const [text, setText] = useState('');
                const deferredText = useDeferredValue(text);

                return (
                    <div>
                        <button onClick={() => startTransition(() => setCount(count + 1))}>Add</button>
                        <input aria-label="Text" onChange={(event) => setText(event.target.value)} value={text} />
                        <p>count {count} {isPending ? 'pending' : 'ready'}</p>
                        <p>deferred {deferredText}</p>
                    </div>
                );
            }
        `);

        const screen = within(runtime.root);

        fireEvent.click(await screen.findByText('Add'));

        await screen.findByText('count 1 ready');

        fireEvent.input(screen.getByLabelText('Text'), {target: {value: 'lap'}});

        await screen.findByText('deferred lap');

        expect(runtime.getErrors()).toEqual([]);
    });

    it('shows a fallback, then content that uses a promise, and hides content that waits again', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {Suspense, use, useState} from 'react';

            const promises = {};

            window.resolvers = {};

            function load(name) {
                promises[name] ||= new Promise((resolve) => { window.resolvers[name] = () => resolve('Loaded ' + name); });

                return promises[name];
            }

            const Content = ({name}) => <b>{use(load(name))}</b>;

            export default function App() {
                const [name, setName] = useState('first');

                return (
                    <div>
                        <button onClick={() => setName('second')}>Next</button>
                        <Suspense fallback={<i>Waiting</i>}>
                            <p title={name}>Beside</p>
                            Plain
                            <Content name={name} />
                        </Suspense>
                    </div>
                );
            }
        `);

        const {resolvers} = window as unknown as {resolvers: Record<string, () => void>};

        const screen = within(runtime.root);

        await screen.findByText('Waiting');

        expect(screen.queryByText('Beside')).not.toBeInTheDocument();

        resolvers.first();

        await screen.findByText('Loaded first');

        expect(screen.queryByText('Waiting')).not.toBeInTheDocument();

        fireEvent.click(screen.getByText('Next'));

        await screen.findByText('Waiting');

        expect(screen.getByText('Beside')).not.toBeVisible();
        expect(screen.getByText('Loaded first')).not.toBeVisible();
        expect(runtime.root).not.toHaveTextContent('Plain');

        resolvers.second();

        await screen.findByText('Loaded second');

        expect(screen.getByText('Beside')).toBeVisible();
        expect(screen.getByText('Beside')).toHaveAttribute('title', 'second');
        expect(runtime.root).toHaveTextContent('Plain');
        expect(runtime.getNodeCounts().known).toBe(runtime.getNodeCounts().live);
        expect(runtime.getErrors()).toEqual([]);
    });

    it('keeps content hidden that is first drawn hidden, until the app shows it', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {Activity, useState} from 'react';

            export default function App() {
                const [isOpen, setIsOpen] = useState(false);

                return (
                    <section>
                        <button onClick={() => setIsOpen(!isOpen)}>Toggle</button>
                        <Activity mode={isOpen ? 'visible' : 'hidden'}><p hidden={false}>Details</p></Activity>
                    </section>
                );
            }
        `);

        const details = await within(runtime.root).findByText('Details');

        expect(details).not.toBeVisible();

        fireEvent.click(within(runtime.root).getByText('Toggle'));

        await waitFor(() => expect(details).toBeVisible());

        fireEvent.click(within(runtime.root).getByText('Toggle'));

        await waitFor(() => expect(details).not.toBeVisible());
    });

    it('creates nothing for renders that React abandons', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {Suspense, use, useDeferredValue, useState} from 'react';

            const endless = new Promise(() => undefined);

            window.renderedTexts = [];

            function Last({text}) {
                window.renderedTexts.push(text);

                if (text && text !== 'done') {
                    use(endless);
                }

                return <b>last {text}</b>;
            }

            const List = ({text}) => (
                <ul>
                    {Array.from({length: 50}, (_, index) => <li key={text + index}>{text} {index}</li>)}
                    <Last text={text} />
                </ul>
            );

            export default function App() {
                const [text, setText] = useState('');
                const deferredText = useDeferredValue(text);

                return (
                    <div>
                        <input aria-label="Text" onChange={(event) => setText(event.target.value)} value={text} />
                        <Suspense fallback="Waiting"><List text={deferredText} /></Suspense>
                    </div>
                );
            }
        `);

        const screen = within(runtime.root);

        const input = await screen.findByLabelText('Text');

        const {renderedTexts} = window as unknown as {renderedTexts: string[]};

        for (const text of ['a', 'ab', 'abc', 'done']) {
            fireEvent.input(input, {target: {value: text}});

            await waitFor(() => expect(renderedTexts).toContain(text));
        }

        await screen.findByText('last done');

        const created = getOperations(runtime).filter(([name]) => name === 'create');

        expect(created.filter(([, , tag]) => tag === 'li')).toHaveLength(100);
        expect(runtime.root.querySelectorAll('li')).toHaveLength(50);
        expect(runtime.getNodeCounts().known).toBe(runtime.getNodeCounts().live);
        expect(runtime.getErrors()).toEqual([]);
    });

    it('acknowledges an event only together with its state when the handler moves the focus', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {useRef, useState} from 'react';

            export default function App() {
                const [text, setText] = useState('');
                const inputRef = useRef(null);

                return (
                    <input
                        aria-label="Code"
                        onChange={(event) => {
                            setText(event.target.value.toUpperCase());
                            inputRef.current.focus();
                            inputRef.current.scrollIntoView();
                        }}
                        ref={inputRef}
                        value={text}
                    />
                );
            }
        `);

        const input = await within(runtime.root).findByLabelText<HTMLInputElement>('Code');

        const messageCount = runtime.getUiMessages().length;

        fireEvent.input(input, {target: {value: 'ab'}});

        await waitFor(() => expect(input).toHaveValue('AB'));

        const [firstMessage] = runtime.getUiMessages().slice(messageCount);

        const inputId = firstMessage.operations[0][1];

        expect(firstMessage.operations).toEqual([
            ['focus', inputId],
            ['scrollIntoView', inputId],
            ['attributes', inputId, {'aria-label': 'Code', value: 'AB'}],
        ]);
    });

    it('sends the state that a layout effect sets in the message that acknowledges the event', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {useLayoutEffect, useState} from 'react';

            export default function App() {
                const [text, setText] = useState('');

                useLayoutEffect(() => { setText(text.toUpperCase()); }, [text]);

                return <input aria-label="Code" onChange={(event) => setText(event.target.value)} value={text} />;
            }
        `);

        const input = await within(runtime.root).findByLabelText('Code');

        const messageCount = runtime.getUiMessages().length;

        fireEvent.input(input, {target: {value: 'ab'}});

        await waitFor(() => expect(input).toHaveValue('AB'));

        expect(runtime.getUiMessages().slice(messageCount)).toHaveLength(1);
    });

    it('ignores the focus of an element that is gone', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {useRef, useState} from 'react';

            export default function App() {
                const [isOpen, setIsOpen] = useState(true);
                const keptRef = useRef(null);

                return (
                    <div>
                        {isOpen && <i ref={(handle) => { keptRef.current ||= handle; }}>Gone</i>}
                        <button onClick={() => setIsOpen(false)}>Close</button>
                        <button onClick={() => keptRef.current.focus()}>Focus</button>
                    </div>
                );
            }
        `);

        const screen = within(runtime.root);

        fireEvent.click(await screen.findByText('Close'));

        await waitFor(() => expect(screen.queryByText('Gone')).not.toBeInTheDocument());

        const sequence = runtime.getUiMessages().at(-1)!.acknowledgedSequence;

        fireEvent.click(screen.getByText('Focus'));

        await waitFor(() => expect(runtime.getUiMessages().at(-1)!.acknowledgedSequence).toBeGreaterThan(sequence));

        expect(getOperations(runtime).filter(([name]) => name === 'focus')).toEqual([]);
    });

    it('runs every hook of React', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import * as ReactModule from 'react';

            const TextContext = ReactModule.createContext('none');
            const subscribe = () => () => undefined;

            const Child = ({ref}) => {
                ReactModule.useImperativeHandle(ref, () => ({answer: 42}), []);

                return <i>{ReactModule.useContext(TextContext)}</i>;
            };

            export default function App() {
                const [steps, addStep] = ReactModule.useReducer((previous, step) => [...previous, step], []);
                const [saved, save, isSaving] = ReactModule.useActionState(async (previous, text) => previous + text, '');
                const [optimisticText, setOptimisticText] = ReactModule.useOptimistic(saved, (previous, text) => text);
                const [, startTransition] = ReactModule.useTransition();
                const childRef = ReactModule.useRef(null);
                const id = ReactModule.useId();
                const external = ReactModule.useSyncExternalStore(subscribe, () => 'external');
                const deferred = ReactModule.useDeferredValue('deferred', 'early');
                const memo = ReactModule.useMemo(() => 'memo', []);
                const onEffect = ReactModule.useEffectEvent((step) => addStep(step));
                const click = ReactModule.useCallback(() => startTransition(() => {
                    setOptimisticText('guess');
                    save('saved');
                }), []);

                ReactModule.useDebugValue('debug');
                ReactModule.useInsertionEffect(() => undefined, []);
                ReactModule.useLayoutEffect(() => addStep('layout ' + childRef.current.answer), []);
                ReactModule.useEffect(() => onEffect('effect'), []);

                return (
                    <TextContext value="context">
                        <Child ref={childRef} />
                        <p id={id}>{[steps.join(), external, deferred, memo, optimisticText, isSaving].join(' ')}</p>
                        <button onClick={click}>Save</button>
                    </TextContext>
                );
            }
        `);

        const screen = within(runtime.root);

        await screen.findByText('layout 42,effect external deferred memo false');
        await screen.findByText('context');

        fireEvent.click(screen.getByText('Save'));

        await screen.findByText('layout 42,effect external deferred memo saved false');

        expect(runtime.getErrors()).toEqual([]);
    });

    it('draws ViewTransition and a Fragment with a ref as plain content', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import {Fragment, ViewTransition, startTransition, useState} from 'react';

            export default function App() {
                const [names, setNames] = useState(['Ana', 'Ben']);

                return (
                    <div>
                        {names.map((name) => (
                            <ViewTransition key={name} onEnter={() => undefined}>
                                <Fragment ref={() => undefined}><p>{name}</p></Fragment>
                            </ViewTransition>
                        ))}
                        <button onClick={() => startTransition(() => setNames(['Cleo', 'Ana']))}>Change</button>
                    </div>
                );
            }
        `);

        const screen = within(runtime.root);

        fireEvent.click(await screen.findByText('Change'));

        await screen.findByText('Cleo');

        expect([...runtime.root.querySelectorAll('p')].map((item) => item.textContent)).toEqual(['Cleo', 'Ana']);
        expect(runtime.getErrors()).toEqual([]);
    });
});
