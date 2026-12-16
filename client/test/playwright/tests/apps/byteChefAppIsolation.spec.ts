import {type Page, expect} from '@playwright/test';
import {type IncomingMessage, type Server, createServer} from 'node:http';
import {type AddressInfo, type Socket} from 'node:net';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {
    type ByteChefAppFileType,
    byteChefAppTest,
    readByteChefAppSource,
    toViewerPath,
} from '../../fixtures/byteChefApp';

const test = mergeTests(loginTest(), byteChefAppTest);

const CONTROL_PATH_PREFIX = '/control-';

const QUIET_PERIOD_MILLISECONDS = 3000;

interface RecordedRequestI {
    kind: 'connect' | 'request' | 'upgrade';
    method: string;
    path: string;
}

interface AttackerServerI {
    close: () => Promise<void>;
    origin: string;
    recordedRequests: RecordedRequestI[];
}

interface HostileAppCaseI {
    appFile: ByteChefAppFileType;
    runningText: string;
}

const HOSTILE_APP_CASES: HostileAppCaseI[] = [
    {appFile: 'evil7', runningText: 'ready 1'},
    {appFile: 'exfil', runningText: 'probe finished'},
];

async function startAttackerServer(): Promise<AttackerServerI> {
    const recordedRequests: RecordedRequestI[] = [];
    const sockets = new Set<Socket>();

    const record = (kind: RecordedRequestI['kind'], incomingMessage: IncomingMessage) =>
        recordedRequests.push({kind, method: incomingMessage.method || '', path: incomingMessage.url || ''});

    const server: Server = createServer((incomingMessage, serverResponse) => {
        record('request', incomingMessage);

        serverResponse.writeHead(200, {'Access-Control-Allow-Origin': '*', 'Content-Type': 'text/plain'});

        serverResponse.end('recorded');
    });

    server.on('connection', (socket: Socket) => {
        sockets.add(socket);

        socket.on('close', () => sockets.delete(socket));
    });

    server.on('connect', (incomingMessage: IncomingMessage, socket: Socket) => {
        record('connect', incomingMessage);

        socket.destroy();
    });

    server.on('upgrade', (incomingMessage: IncomingMessage, socket: Socket) => {
        record('upgrade', incomingMessage);

        socket.destroy();
    });

    await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));

    const {port} = server.address() as AddressInfo;

    return {
        close: () =>
            new Promise<void>((resolve) => {
                for (const socket of sockets) {
                    socket.destroy();
                }

                server.close(() => resolve());
            }),
        origin: `127.0.0.1:${port}`,
        recordedRequests,
    };
}

async function openUnprotectedControlPage(page: Page, attackerOrigin: string): Promise<void> {
    const attackerUrl = `http://${attackerOrigin}${CONTROL_PATH_PREFIX}`;

    await page.setContent(`<!doctype html>
        <html>
            <body>
                <img alt="" src="${attackerUrl}img">
                <div style="background-image: url(${attackerUrl}css); height: 10px"></div>
                <script>
                    fetch('${attackerUrl}fetch', {mode: 'no-cors'}).catch(() => undefined);
                    new Worker(URL.createObjectURL(new Blob(["fetch('${attackerUrl}worker', {mode: 'no-cors'})"])));
                </script>
            </body>
        </html>`);
}

function getAppRequests(attackerServer: AttackerServerI): RecordedRequestI[] {
    return attackerServer.recordedRequests.filter(
        (recordedRequest) => !recordedRequest.path.startsWith(CONTROL_PATH_PREFIX)
    );
}

test.describe('Isolation of apps run by ByteChef', () => {
    let attackerServer: AttackerServerI;

    test.beforeEach(async () => {
        attackerServer = await startAttackerServer();
    });

    test.afterEach(async () => {
        await attackerServer.close();
    });

    for (const {appFile, runningText} of HOSTILE_APP_CASES) {
        test(`the control page leaks and the hostile app ${appFile} sends nothing to the attacker during a quiet period`, async ({
            authenticatedPage,
            browser,
            createByteChefApp,
        }) => {
            const controlContext = await browser.newContext();

            try {
                const controlPage = await controlContext.newPage();

                await openUnprotectedControlPage(controlPage, attackerServer.origin);

                await expect
                    .poll(() => attackerServer.recordedRequests.length, {timeout: 10000})
                    .toBeGreaterThanOrEqual(1);
            } finally {
                await controlContext.close();
            }

            const controlRequestCount = attackerServer.recordedRequests.length;

            const app = await createByteChefApp({source: readByteChefAppSource(appFile, attackerServer.origin)});

            await authenticatedPage.goto(toViewerPath(app.instanceId, true));

            await expect(authenticatedPage.frameLocator('iframe').getByText(runningText)).toBeVisible({
                timeout: 15000,
            });

            await authenticatedPage.waitForTimeout(QUIET_PERIOD_MILLISECONDS);

            await expect(authenticatedPage.locator('iframe')).toHaveCount(1);

            expect(getAppRequests(attackerServer)).toEqual([]);

            expect(attackerServer.recordedRequests).toHaveLength(controlRequestCount);
        });
    }
});
