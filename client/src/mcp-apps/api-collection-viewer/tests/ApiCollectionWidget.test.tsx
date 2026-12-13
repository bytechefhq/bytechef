import {act, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ApiCollectionWidget from '../ApiCollectionWidget';

const hoisted = vi.hoisted(() => ({
    apps: [] as Array<{ontoolresult?: (result: {structuredContent?: unknown}) => void}>,
    connectResult: {reject: false},
}));

vi.mock('@modelcontextprotocol/ext-apps', () => ({
    App: class {
        connect = vi.fn(() =>
            hoisted.connectResult.reject ? Promise.reject(new Error('no host')) : Promise.resolve()
        );
        ontoolresult?: (result: {structuredContent?: unknown}) => void;

        constructor() {
            hoisted.apps.push(this);
        }
    },
}));

describe('ApiCollectionWidget', () => {
    beforeEach(() => {
        hoisted.apps.length = 0;
        hoisted.connectResult.reject = false;
    });

    afterEach(() => {
        delete window.__pushToolResult;
    });

    it('renders the fixture without connecting in fixture mode', () => {
        render(<ApiCollectionWidget fixtureMode={true} />);

        expect(screen.getByRole('heading', {name: 'Customers API'})).toBeInTheDocument();
        expect(hoisted.apps).toHaveLength(0);
    });

    it('ignores an unreadable result and renders the API collection once it arrives', async () => {
        render(<ApiCollectionWidget fixtureMode={false} />);

        expect(await screen.findByText('Waiting for an API collection…')).toBeInTheDocument();

        act(() => hoisted.apps[0].ontoolresult?.({structuredContent: {error: 'API collection 7 not found.'}}));

        expect(screen.getByText('Waiting for an API collection…')).toBeInTheDocument();

        act(() => hoisted.apps[0].ontoolresult?.({structuredContent: {endpoints: [], name: 'Orders API'}}));

        expect(screen.getByRole('heading', {name: 'Orders API'})).toBeInTheDocument();
    });

    it('reports a failed host connection', async () => {
        hoisted.connectResult.reject = true;

        render(<ApiCollectionWidget fixtureMode={false} />);

        expect(await screen.findByText('Could not connect to the MCP host.')).toBeInTheDocument();
    });
});
