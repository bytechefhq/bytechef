import {act, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import McpAppWidgetRoot, {type ToolResultI} from '../McpAppWidgetRoot';

const hoisted = vi.hoisted(() => ({
    apps: [] as Array<{
        connect: ReturnType<typeof vi.fn>;
        ontoolresult?: (result: ToolResultI) => void;
    }>,
    connectResult: {reject: false},
}));

vi.mock('@modelcontextprotocol/ext-apps', () => ({
    App: class {
        connect = vi.fn(() =>
            hoisted.connectResult.reject ? Promise.reject(new Error('no host')) : Promise.resolve()
        );
        ontoolresult?: (result: ToolResultI) => void;

        constructor() {
            hoisted.apps.push(this);
        }
    },
}));

interface GreetingI {
    text: string;
}

function extractGreeting(structuredContent: unknown): GreetingI | undefined {
    const text = (structuredContent as {text?: unknown} | undefined)?.text;

    return typeof text === 'string' ? {text} : undefined;
}

function renderRoot(fixtureMode: boolean) {
    return render(
        <McpAppWidgetRoot<GreetingI>
            appName="Test Viewer"
            appTitle="Test"
            extractData={extractGreeting}
            fixtureData={{text: 'fixture greeting'}}
            fixtureMode={fixtureMode}
            renderData={(greeting) => <p>{greeting.text}</p>}
            waitingMessage="Waiting for a greeting…"
        />
    );
}

describe('McpAppWidgetRoot', () => {
    beforeEach(() => {
        hoisted.apps.length = 0;
        hoisted.connectResult.reject = false;
    });

    afterEach(() => {
        delete window.__pushToolResult;
    });

    it('renders the fixture without connecting in fixture mode', () => {
        renderRoot(true);

        expect(screen.getByText('fixture greeting')).toBeInTheDocument();
        expect(hoisted.apps).toHaveLength(0);
    });

    it('waits for a tool result once connected and renders it', async () => {
        renderRoot(false);

        await waitFor(() => expect(screen.getByText('Waiting for a greeting…')).toBeInTheDocument());

        act(() => hoisted.apps[0].ontoolresult?.({structuredContent: {text: 'hello from the host'}}));

        expect(screen.getByText('hello from the host')).toBeInTheDocument();
    });

    it('reports a tool result it cannot read instead of waiting', async () => {
        renderRoot(false);

        await waitFor(() => expect(screen.getByText('Waiting for a greeting…')).toBeInTheDocument());

        act(() =>
            hoisted.apps[0].ontoolresult?.({
                content: [{text: 'Greeting format changed', type: 'text'}],
                structuredContent: {other: 1},
            })
        );

        expect(screen.getByRole('alert')).toHaveTextContent('The tool returned a result this viewer cannot show.');
        expect(screen.getByRole('alert')).toHaveTextContent('Greeting format changed');
        expect(screen.queryByText('Waiting for a greeting…')).not.toBeInTheDocument();
    });

    it('shows the tool error of a failed result without structured content', async () => {
        renderRoot(false);

        await waitFor(() => expect(screen.getByText('Waiting for a greeting…')).toBeInTheDocument());

        act(() =>
            hoisted.apps[0].ontoolresult?.({
                content: [{text: 'Data table 42 not found', type: 'text'}],
                isError: true,
            })
        );

        expect(screen.getByRole('alert')).toHaveTextContent('The tool call failed.');
        expect(screen.getByRole('alert')).toHaveTextContent('Data table 42 not found');
        expect(screen.queryByText('Waiting for a greeting…')).not.toBeInTheDocument();
    });

    it('clears an earlier result when a later tool call fails', async () => {
        renderRoot(false);

        await waitFor(() => expect(screen.getByText('Waiting for a greeting…')).toBeInTheDocument());

        act(() => hoisted.apps[0].ontoolresult?.({structuredContent: {text: 'hello from the host'}}));

        expect(screen.getByText('hello from the host')).toBeInTheDocument();

        act(() =>
            hoisted.apps[0].ontoolresult?.({
                content: [{text: 'Access denied', type: 'text'}],
                isError: true,
                structuredContent: {text: 'stale greeting'},
            })
        );

        expect(screen.queryByText('hello from the host')).not.toBeInTheDocument();
        expect(screen.queryByText('stale greeting')).not.toBeInTheDocument();
        expect(screen.getByRole('alert')).toHaveTextContent('Access denied');
    });

    it('shows a generic message for a failed result without text', async () => {
        renderRoot(false);

        await waitFor(() => expect(screen.getByText('Waiting for a greeting…')).toBeInTheDocument());

        act(() => hoisted.apps[0].ontoolresult?.({content: [], isError: true}));

        expect(screen.getByRole('alert')).toHaveTextContent('The tool call failed.');
    });

    it('recovers from a failed result when a later result succeeds', async () => {
        renderRoot(false);

        await waitFor(() => expect(screen.getByText('Waiting for a greeting…')).toBeInTheDocument());

        act(() => hoisted.apps[0].ontoolresult?.({content: [{text: 'Timed out', type: 'text'}], isError: true}));

        expect(screen.getByRole('alert')).toBeInTheDocument();

        act(() => hoisted.apps[0].ontoolresult?.({structuredContent: {text: 'second try'}}));

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        expect(screen.getByText('second try')).toBeInTheDocument();
    });

    it('reports a failed host connection', async () => {
        hoisted.connectResult.reject = true;

        renderRoot(false);

        await waitFor(() => expect(screen.getByText('Could not connect to the MCP host.')).toBeInTheDocument());
    });

    it('accepts results pushed through the dev harness', () => {
        renderRoot(true);

        act(() => window.__pushToolResult?.({structuredContent: {text: 'pushed greeting'}}));

        expect(screen.getByText('pushed greeting')).toBeInTheDocument();
    });
});
