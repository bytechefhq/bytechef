import {fireEvent, waitFor, within} from '@testing-library/dom';
import {afterEach, describe, expect, it} from 'vitest';

import {compileApp, createTestRuntime, readFixture, stopTestRuntime} from './testRuntime';

import type {CallMessageI} from '../protocol';

const THROWING_APP = `import {useState} from 'react';

export default function App() {
    const [isBroken, setIsBroken] = useState(false);

    if (isBroken) {
        throw new Error('Broken screen');
    }

    return (
        <div>
            <button onClick={() => setIsBroken(true)}>Break</button>
            <button
                onClick={() => {
                    throw new Error('Broken button');
                }}
            >
                Throw
            </button>
            <button onClick={async () => { throw new Error('Broken promise'); }}>Reject</button>
        </div>
    );
}
`;

function findLine(source: string, text: string) {
    return source.split('\n').findIndex((line) => line.includes(text)) + 1;
}

describe('runtime', () => {
    afterEach(stopTestRuntime);

    it.each([
        ['with', true],
        ['without', false],
    ])('reports an error while rendering once, with its line, and clears the screen %s an icon', async (_, hasIcon) => {
        const runtime = await createTestRuntime();

        runtime.start(THROWING_APP, hasIcon);

        fireEvent.click(await within(runtime.root).findByText('Break'));

        await waitFor(() => expect(runtime.root).toBeEmptyDOMElement());

        expect(runtime.getErrors()).toEqual([
            {
                kind: 'error',
                line: findLine(compileApp(THROWING_APP), 'Broken screen'),
                message: 'Broken screen',
                version: 1,
                where: 'render',
            },
        ]);
    });

    it('reports an error of an event handler and keeps the app alive', async () => {
        const runtime = await createTestRuntime();

        runtime.start(THROWING_APP);

        const button = await within(runtime.root).findByText('Throw');

        for (let count = 0; count < 100; count++) {
            fireEvent.click(button);
        }

        await waitFor(() => expect(runtime.getUiMessages().at(-1)!.acknowledgedSequence).toBe(100));

        expect(runtime.getErrors()).toEqual([
            {
                kind: 'error',
                line: findLine(compileApp(THROWING_APP), 'Broken button'),
                message: 'Broken button',
                version: 1,
                where: 'event',
            },
        ]);
        expect(button).toBeInTheDocument();
    });

    it('reports an app without a default component', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`export const App = () => null;`);

        expect(runtime.getErrors()).toEqual([
            expect.objectContaining({message: 'App.tsx must export a component as default.', where: 'script'}),
        ]);
    });

    it.each([
        ['memo', `memo(() => <p>Started</p>)`],
        ['forwardRef', `forwardRef(() => <p>Started</p>)`],
        ['memo of forwardRef', `memo(forwardRef(() => <p>Started</p>))`],
        ['lazy', `lazy(async () => ({default: () => <p>Started</p>}))`],
    ])('takes a default export made with %s', async (name, component) => {
        const runtime = await createTestRuntime();

        runtime.start(`import {forwardRef, lazy, memo} from 'react';\nexport default ${component};`);

        await within(runtime.root).findByText('Started');

        expect(runtime.getErrors()).toEqual([]);
    });

    it.each(['<p>Started</p>', '{title: "App"}', 'null'])('refuses %s as the default export', async (value) => {
        const runtime = await createTestRuntime();

        runtime.start(`export default ${value};`);

        expect(runtime.getErrors().map(({message}) => message)).toEqual([
            'App.tsx must export a component as default.',
        ]);
    });

    it('runs a workflow without input when a button passes its event', async () => {
        const runtime = await createTestRuntime(() => ({
            errorMessage: null,
            result: 'Done',
            runId: 'run-1',
            status: 'COMPLETED',
            workflowKey: 'sync',
        }));

        runtime.start(`
            import {Button, useWorkflow} from '@bytechef/app';

            export default function App() {
                const workflow = useWorkflow('sync');

                return <div><Button onClick={workflow.run}>Sync</Button><p>{workflow.data}</p></div>;
            }
        `);

        fireEvent.click(await within(runtime.root).findByText('Sync'));

        await within(runtime.root).findByText('Done');

        expect(runtime.getCalls().map(({input}) => input)).toEqual([{}]);
    });

    it.each(['lodash', 'toString'])('reports the import of %s, with its line', async (name) => {
        const runtime = await createTestRuntime();

        runtime.start(`import React from 'react';\nimport * as other from '${name}';\nexport default () => other;`);

        const [error] = runtime.getErrors();

        expect(error.message).toBe(`Cannot import '${name}'. Only 'react' and '@bytechef/app' are available.`);
        expect(error.line).toBeGreaterThan(1);
    });

    it('takes a default import of React', async () => {
        const runtime = await createTestRuntime();

        runtime.start(`
            import React, {useState} from 'react';

            export default function App() {
                const [text] = useState('Started');

                return <React.Fragment>{text}</React.Fragment>;
            }
        `);

        await within(runtime.root).findByText('Started');
    });

    it('ignores messages it does not know', async () => {
        const runtime = await createTestRuntime();

        runtime.start(THROWING_APP);

        await within(runtime.root).findByText('Throw');

        const messageCount = runtime.messages.length;

        const event = {kind: 'event', sequence: 1, target: {}, type: 'click', version: 1};

        for (const data of [
            undefined,
            null,
            'click',
            {},
            {...event, nodeId: 9999},
            {...event, nodeId: 4, version: 2},
        ]) {
            runtime.receiveMessage(data);
        }

        runtime.receiveMessage({id: 12345, kind: 'result', value: 1, version: 1});

        expect(runtime.getErrors()).toEqual([]);
        expect(runtime.messages.slice(messageCount).filter(({kind}) => kind !== 'ui')).toEqual([]);
    });

    it('shows requests, filters them and adds one', async () => {
        const rows = [{createdAt: '2026-11-03T09:00:00Z', id: 1, item: 'Stand', reason: 'Back', status: 'Approved'}];

        const runtime = await createTestRuntime(({method, values}: CallMessageI) => {
            if (method === 'insert') {
                rows.unshift({
                    createdAt: '2026-12-01T09:00:00Z',
                    id: 2,
                    item: '',
                    reason: '',
                    status: 'Waiting',
                    ...values,
                });

                return rows[0];
            }

            return {rows, total: rows.length};
        });

        runtime.start(readFixture('requests'));

        const screen = within(runtime.root);

        await screen.findByText('Stand');

        fireEvent.input(screen.getByLabelText('Item'), {target: {value: 'Headset'}});
        fireEvent.input(screen.getByLabelText('Reason'), {target: {value: 'Calls'}});
        fireEvent.click(screen.getByRole('button', {name: 'Submit request'}));

        await screen.findByText('Headset');

        fireEvent.change(screen.getByLabelText('Status'), {target: {value: 'Approved'}});

        await waitFor(() =>
            expect(runtime.getCalls().at(-1)!.query).toEqual({
                conditions: [[{column: 'status', operation: 'EQUALS', value: 'Approved'}]],
                sorts: [{column: 'createdAt', direction: 'DESC'}],
            })
        );

        expect(runtime.getErrors()).toEqual([]);
    });

    it('shows the message of the server when the rows cannot be loaded', async () => {
        const runtime = await createTestRuntime(() => {
            throw new Error('The data table is unavailable');
        });

        runtime.start(readFixture('stock'));

        await within(runtime.root).findByText('The data table is unavailable');
    });

    it('adds up amounts that came as text', async () => {
        const runtime = await createTestRuntime(() => ({
            rows: [
                {amount: '100.50', category: 'Food', date: '2026-12-01', description: 'Lunch', id: 1},
                {amount: 20, category: 'Food', date: '2026-12-02', description: 'Coffee', id: '2'},
            ],
            total: 2,
        }));

        runtime.start(readFixture('expenses'));

        expect(await within(runtime.root).findAllByText('120.50')).toHaveLength(2);
    });

    it('says that a run waits for a person', async () => {
        const runtime = await createTestRuntime(() => ({
            errorMessage: null,
            result: null,
            runId: 'run-1',
            status: 'APPROVAL_REQUIRED',
            workflowKey: 'requestLeave',
        }));

        runtime.start(readFixture('leave'));

        const screen = within(runtime.root);

        fireEvent.input(await screen.findByLabelText('Start date'), {target: {value: '2026-12-10'}});
        fireEvent.input(screen.getByLabelText('End date'), {target: {value: '2026-12-15'}});

        await screen.findByText('4 working days');

        fireEvent.click(screen.getByRole('button', {name: 'Send request'}));

        await screen.findByText('Waiting for approval');

        expect(runtime.getCalls()[0].input).toEqual({days: 4, endDate: '2026-12-15', startDate: '2026-12-10'});
    });
});
