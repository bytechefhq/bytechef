import {waitFor, within} from '@testing-library/dom';
import {afterEach, describe, expect, it, vi} from 'vitest';

import {type CompiledI, compileSource} from '../../viewer/compileSource';
import {createWorkerSource} from '../workerSource';
import {TEST_USER, createTestRuntime, stopTestRuntime} from './testRuntime';

import type {LocatedMessageI, OperationType} from '../protocol';

async function startApp(body: string, before = '') {
    const source = [
        "import {Button, Card, Form, Input, Table} from '@bytechef/app';",
        "import React, {cloneElement, memo, useState} from 'react';",
        before,
        'export default function App() {',
        body,
        '}',
    ].join('\n');

    const {code} = compileSource({source, withLines: true}) as CompiledI;

    const runtime = await createTestRuntime();

    (globalThis as Record<string, unknown>).__start = (await import('../runtime')).startApp;

    new Function(createWorkerSource('', TEST_USER, code, false, true))();

    await waitFor(() => expect(runtime.root).not.toBeEmptyDOMElement());

    let requestId = 0;

    const locate = (nodeId: number) => {
        runtime.receiveMessage({kind: 'locate', nodeId, requestId: ++requestId, version: 1});

        const {column, line} = vi
            .mocked(self.postMessage)
            .mock.calls.map(([message]) => message as LocatedMessageI)
            .findLast((message) => message.kind === 'located' && message.requestId === requestId)!;

        return {column, text: source.split('\n')[(line ?? 0) - 1]?.trim()};
    };

    const findNodeId = (tag: string, index = 0) =>
        runtime
            .getUiMessages()
            .flatMap(({operations}) => operations)
            .filter(
                (operation): operation is Extract<OperationType, ['create', ...unknown[]]> => operation[0] === 'create'
            )
            .filter(([, , createdTag]) => createdTag === tag)[index][1];

    return {...runtime, findNodeId, locate, screen: within(runtime.root)};
}

describe('locate', () => {
    afterEach(stopTestRuntime);

    it('finds the line of a tag and of a component of the library', async () => {
        const {findNodeId, locate} = await startApp(
            'return (\n<Card title="Requests">\n<em>One</em>\n<Input label="Name" />\n</Card>\n);'
        );

        expect(locate(findNodeId('em')).text).toBe('<em>One</em>');
        expect(locate(findNodeId('input')).text).toBe('<Input label="Name" />');
        expect(locate(findNodeId('h2')).text).toBe('<Card title="Requests">');
    });

    it('finds the line inside a component of the app, also with memo and rows', async () => {
        const {findNodeId, locate} = await startApp(
            'return <Card>{[1, 2].map((id) => <Row id={id} key={id} />)}</Card>;',
            'const Row = memo(({id}) => \n<b>{id}</b>\n);'
        );

        expect(locate(findNodeId('b', 0)).text).toBe('<b>{id}</b>');
        expect(locate(findNodeId('b', 1)).text).toBe('<b>{id}</b>');
    });

    it('keeps the line of a cloned element', async () => {
        const {findNodeId, locate} = await startApp(
            "const link = \n<em>One</em>;\nreturn cloneElement(link, {title: 'x'});"
        );

        expect(locate(findNodeId('em')).text).toBe('<em>One</em>;');
    });

    it('finds the column of a cell with and without render', async () => {
        const {findNodeId, locate} = await startApp(
            [
                'return (',
                '<Table',
                "columns={[{key: 'name', title: 'Name'}, {key: 'status', render: () =>",
                '<b>Open</b>',
                "}]} rows={[{id: 1, name: 'Ana'}]} />",
                ');',
            ].join('\n')
        );

        expect(locate(findNodeId('th', 1))).toEqual({column: 'status', text: '<Table'});
        expect(locate(findNodeId('td', 0))).toEqual({column: 'name', text: '<Table'});
        expect(locate(findNodeId('b'))).toEqual({column: 'status', text: '<b>Open</b>'});
        expect(locate(findNodeId('table'))).toEqual({column: undefined, text: '<Table'});
    });

    it('does not take the key of a cell that the app wrote', async () => {
        const {findNodeId, locate} = await startApp(
            'return <table><tbody><tr>\n<td key="secret">1</td>\n</tr></tbody></table>;'
        );

        expect(locate(findNodeId('td'))).toEqual({column: undefined, text: '<td key="secret">1</td>'});
    });

    it('follows the line of a branch after a change', async () => {
        const {findNodeId, locate, screen} = await startApp(
            [
                'const [isOn, setIsOn] = useState(false);',
                'return isOn ?',
                '<button onClick={() => setIsOn(false)}>On</button> :',
                '<button onClick={() => setIsOn(true)}>Off</button>;',
            ].join('\n')
        );

        expect(locate(findNodeId('button')).text).toContain('Off');

        screen.getByText('Off').click();

        await screen.findByText('On');

        expect(locate(findNodeId('button')).text).toContain('On');
    });

    it('answers without a line for an unknown element', async () => {
        const {locate} = await startApp('return <b>1</b>;');

        expect(locate(999)).toEqual({column: undefined, text: undefined});
    });

    it('does not show the note to components', async () => {
        const {findNodeId, root} = await startApp(
            'return <Names one="1" />;',
            'const Names = (props) => <b>{Object.keys(props).join()}</b>;'
        );

        expect(findNodeId('b')).toBeGreaterThan(0);
        expect(root).toHaveTextContent(/^one$/);
    });
});
