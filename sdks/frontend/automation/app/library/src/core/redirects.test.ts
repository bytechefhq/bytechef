import {createServer, type IncomingMessage, type Server, type ServerResponse} from 'node:http';
import type {AddressInfo} from 'node:net';

import {afterEach, describe, expect, it} from 'vitest';

import {mockFetch} from '../test/mockFetch';
import {type BytechefClient, createBytechefClient} from './client';
import {BytechefAppError} from './errors';

const APP_KEY = 'key-secret';
const USER_TOKEN = 'token-secret';

const ADDRESS_HELP =
    'correct the ByteChef address in BYTECHEF_URL or the url option, for example https instead of http';
const API_CALL_HELP =
    "either the ByteChef address in BYTECHEF_URL or the url option is wrong, for example http instead of https, or the endpoint's workflow answers with a redirect itself";

interface LocalServerI {
    requests: Array<{headers: IncomingMessage['headers']; url: string | undefined}>;
    url: string;
}

const servers: Server[] = [];

async function startServer(answer: (response: ServerResponse) => void): Promise<LocalServerI> {
    const requests: LocalServerI['requests'] = [];
    const server = createServer((request, response) => {
        requests.push({headers: request.headers, url: request.url});
        answer(response);
    });

    servers.push(server);

    await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));

    return {requests, url: `http://127.0.0.1:${(server.address() as AddressInfo).port}`};
}

function clientFor(url: string, fetchImpl?: typeof fetch): BytechefClient {
    return createBytechefClient({appKey: APP_KEY, fetch: fetchImpl, timeoutMs: 5_000, url, userToken: USER_TOKEN});
}

async function errorOf(call: Promise<unknown>): Promise<BytechefAppError> {
    const error = await call.catch((caught: unknown) => caught);

    expect(error).toBeInstanceOf(BytechefAppError);

    return error as BytechefAppError;
}

const CALLS: Array<[string, (client: BytechefClient) => Promise<unknown>]> = [
    ['actions.execute', (client) => client.actions.execute('crm', 'create', {})],
    ['api.call', (client) => client.api.call({method: 'GET', path: 'v1/crm/contacts'})],
    ['auth.getCurrentUser', (client) => client.auth.getCurrentUser()],
    ['context.get', (client) => client.context.get()],
    ['proxy', (client) => client.proxy('crm', {method: 'GET', path: '/x'})],
    ['tables.own.delete', (client) => client.tables.own.delete('orders', 1)],
    ['tables.own.getFile', (client) => client.tables.own.getFile('orders', 1, 'photo')],
    ['tables.own.list', (client) => client.tables.own.list('orders')],
    ['tables.own.update', (client) => client.tables.own.update('orders', 1, {})],
    ['tables.own.uploadFile', (client) => client.tables.own.uploadFile('orders', 'photo', new File(['a'], 'a.txt'))],
    ['tools.list', (client) => client.tools.list()],
    ['workflows.execute', (client) => client.workflows.execute('approve', {})],
];

describe('a redirect', () => {
    afterEach(async () => {
        await Promise.all(
            servers.splice(0).map(
                (server) =>
                    new Promise((resolve) => {
                        server.close(resolve);
                        server.closeAllConnections();
                    })
            )
        );
    });

    it.each(CALLS)('%s is not followed to another host', async (name, call) => {
        const target = await startServer((response) => response.end('[]'));
        const first = await startServer((response) =>
            response.writeHead(307, {location: `${target.url}/moved?secret=in-address`}).end()
        );
        const error = await errorOf(call(clientFor(first.url)));

        expect(target.requests).toEqual([]);
        expect(first.requests).toHaveLength(1);
        expect(first.requests[0]!.headers['x-bytechef-user-token']).toBe(USER_TOKEN);
        expect(error).toMatchObject({code: 'REDIRECTED', status: 307});
        expect(error.message).toBe(
            `ByteChef answered 307 with a redirect to ${new URL(target.url).host}, which is not followed; ${
                name === 'api.call' ? API_CALL_HELP : ADDRESS_HELP
            }`
        );
    });

    it.each([301, 302, 303, 307, 308])('with status %i is not followed on the same host', async (status) => {
        const server = await startServer((response) => response.writeHead(status, {location: '/moved'}).end());
        const error = await errorOf(clientFor(server.url).tables.own.insert('orders', {}));

        expect(server.requests.map(({url}) => url)).toEqual(['/api/app/v1/tables/orders/rows?rows=OWN']);
        expect(error).toMatchObject({code: 'REDIRECTED', status});
        expect(error.message).toContain(`ByteChef answered ${status} with a redirect, which is not followed`);
    });

    it.each([
        ['a user and a password', `https://${APP_KEY}:${USER_TOKEN}@other.example/a?b=c`, ' to other.example,'],
        ['no scheme', '//other.example/a?b=c', ' to other.example,'],
        ['no host', '/a?b=c', 'with a redirect,'],
        ['nothing readable', 'http://[', 'with a redirect,'],
        ['no location', undefined, 'with a redirect,'],
    ])('names only the host of an address with %s', async (_name, location, expected) => {
        const headers = location === undefined ? undefined : {location};
        const {fetch} = mockFetch(new Response(null, {headers, status: 302}));
        const error = await errorOf(clientFor('https://bc.example', fetch).tools.list());
        const text = [error.message, error.stack, JSON.stringify(error), String(error.cause)].join('\n');

        expect(error.message).toContain(expected);
        expect(text).not.toContain(APP_KEY);
        expect(text).not.toContain(USER_TOKEN);
        expect(text).not.toContain('b=c');
    });

    it('is an error too when the runtime hides it behind an opaque answer', async () => {
        const opaque = {body: null, headers: new Headers(), ok: false, status: 0, type: 'opaqueredirect'};
        const {calls, fetch} = mockFetch(() => opaque as unknown as Response);
        const error = await errorOf(clientFor('https://bc.example', fetch).api.call({method: 'GET', path: 'v1/a/b'}));

        expect(calls[0]!.init?.redirect).toBe('manual');
        expect(error.code).toBe('REDIRECTED');
        expect(error.status).toBeUndefined();
        expect(error.message).toContain('ByteChef answered with a redirect, which is not followed');
    });

    it('is an error too when the body of the answer is a stream that cannot be cancelled', async () => {
        const answer = {body: {}, headers: new Headers({location: '/moved'}), ok: false, status: 302, type: 'default'};
        const {fetch} = mockFetch(() => answer as unknown as Response);

        await expect(clientFor('https://bc.example', fetch).tools.list()).rejects.toMatchObject({
            code: 'REDIRECTED',
            status: 302,
        });
    });

    it('is not what a 304 of an API endpoint is', async () => {
        const {fetch} = mockFetch(new Response(null, {status: 304}));

        await expect(
            clientFor('https://bc.example', fetch).api.call({method: 'GET', path: 'v1/a/b'})
        ).resolves.toMatchObject({status: 304});
    });
});
