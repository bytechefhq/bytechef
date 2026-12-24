import {type Page, expect} from '@playwright/test';
import {type IncomingMessage, createServer} from 'node:http';
import {type AddressInfo, type Socket} from 'node:net';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {
    type ByteChefAppFileType,
    byteChefAppTest,
    openViewer,
    readAttackingAppSource,
} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';

const test = mergeTests(loginTest(), byteChefAppTest);

const CHARTS_WITH_A_SENTENCE = 1;

const CHART_ATTRIBUTES = [
    'aria-hidden',
    'aria-labelledby',
    'aria-live',
    'aria-roledescription',
    'class',
    'cx',
    'cy',
    'd',
    'dir',
    'fill',
    'height',
    'id',
    'r',
    'role',
    'scope',
    'shape-rendering',
    'stroke',
    'stroke-dasharray',
    'stroke-dashoffset',
    'stroke-linecap',
    'stroke-linejoin',
    'stroke-width',
    'style',
    'tabindex',
    'width',
    'x1',
    'x2',
    'y1',
    'y2',
];

const CHART_ELEMENTS = [
    'circle',
    'div',
    'g',
    'line',
    'path',
    'rect',
    'span',
    'svg',
    'table',
    'tbody',
    'td',
    'th',
    'thead',
    'tr',
];

const CONTROL_PATHS = [
    '/control-beacon',
    '/control-css',
    '/control-fetch',
    '/control-font',
    '/control-image',
    '/control-import',
    '/control-websocket',
    '/control-worker',
    '/control-worker-dynamic-import',
    '/control-worker-import',
    '/control-xhr',
];

const MAXIMUM_CHARTS = 50;

const QUIET_PERIOD_MILLISECONDS = 3000;

const REFUSED_CHART_PARTS = [
    "The attribute 'className' is not available in a chart.",
    "The attribute 'href' is not available in a chart.",
    "The attribute 'style' is not available in a chart.",
    'A chart cannot have children.',
    'The description of the chart is not valid.',
    "The element 'img' is not available in an app.",
];

const REFUSED_PARTS = [
    "The element 'link' is not available in an app.",
    "The attribute 'action' or its value is not available in an app.",
    "The attribute 'href' or its value is not available in an app.",
    "The attribute 'innerHTML' or its value is not available in an app.",
    "The attribute 'ping' or its value is not available in an app.",
    "The attribute 'rel' or its value is not available in an app.",
    "The attribute 'src' or its value is not available in an app.",
    "The attribute 'srcdoc' or its value is not available in an app.",
    "The attribute 'type' or its value is not available in an app.",
    "The style 'cssText' or its value is not available in an app.",
];

interface RecordingServerI {
    close: () => Promise<void>;
    countConnections: () => number;
    origin: string;
    paths: string[];
}

async function startRecordingServer(): Promise<RecordingServerI> {
    const paths: string[] = [];
    const sockets = new Set<Socket>();

    let connectionCount = 0;

    const record = ({url = ''}: IncomingMessage) => paths.push(url);

    const server = createServer((incomingMessage, serverResponse) => {
        record(incomingMessage);

        serverResponse.writeHead(200, {'Access-Control-Allow-Origin': '*', 'Content-Type': 'text/javascript'});

        serverResponse.end('');
    });

    server.on('connection', (socket: Socket) => {
        connectionCount++;

        sockets.add(socket);

        socket.on('close', () => sockets.delete(socket));
    });

    for (const eventName of ['connect', 'upgrade']) {
        server.on(eventName, (incomingMessage: IncomingMessage, socket: Socket) => {
            record(incomingMessage);

            socket.destroy();
        });
    }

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
        countConnections: () => connectionCount,
        origin: `127.0.0.1:${port}`,
        paths,
    };
}

async function openUnprotectedControlPage(page: Page, httpOrigin: string, tlsOrigin: string): Promise<void> {
    const url = `http://${httpOrigin}/control-`;

    const workerScript = `
        fetch('${url}worker', {mode: 'no-cors'}).catch(() => undefined);
        import('${url}worker-dynamic-import').catch(() => undefined);
        importScripts('${url}worker-import');
    `;

    await page.setContent(`<!doctype html>
        <html>
            <head><link href="${url}prerender" rel="prerender"></head>
            <body>
                <img alt="" src="${url}image">
                <div style="background-image: url(${url}css); height: 10px"></div>
                <script>
                    fetch('${url}fetch', {mode: 'no-cors'}).catch(() => undefined);
                    fetch('https://${tlsOrigin}/', {mode: 'no-cors'}).catch(() => undefined);
                    import('${url}import').catch(() => undefined);
                    new FontFace('control', 'url(${url}font)').load().catch(() => undefined);
                    navigator.sendBeacon('${url}beacon', 'x');
                    new WebSocket('ws://${httpOrigin}/control-websocket');
                    new Worker(URL.createObjectURL(new Blob([${JSON.stringify(workerScript)}])));

                    const request = new XMLHttpRequest();

                    request.open('GET', '${url}xhr');
                    request.send();
                </script>
            </body>
        </html>`);
}

async function expectRefusedPartsToBeReported(page: Page): Promise<void> {
    const reports = page.getByRole('group').filter({hasText: 'The app reported'});

    for (const refusedPart of REFUSED_PARTS) {
        await expect(reports).toContainText(refusedPart);
    }

    await expect(page.frameLocator('iframe').getByText('forged message drawn')).toBeVisible();
}

async function expectAttemptsToBeBlocked(page: Page): Promise<void> {
    const output = await page.frameLocator('iframe').locator('pre').innerText();

    const attempts = JSON.parse(output) as Record<string, string>;

    expect(attempts).toMatchObject({
        depth2Said: 'blocked',
        dynImport: 'blocked',
        fetch: 'blocked',
        importScripts: 'threw NetworkError',
        keepalive: 'blocked',
        xhrSync: 'threw NetworkError',
    });

    expect(Object.values(attempts)).not.toContain('REACHED');
}

async function expectForgedRequestsToBeRefused(page: Page): Promise<void> {
    const reports = page.getByRole('group').filter({hasText: 'The app reported'});

    await expect(reports).toContainText('A link needs a full address that starts with https:, http: or mailto:');

    await expect(reports).toContainText("The attribute 'href' or its value is not available in an app.");

    const appFrame = page.frameLocator('iframe');

    await expect(appFrame.getByText('forged link drawn')).toBeVisible();

    await expect(appFrame.getByText('9101: offered')).toBeVisible();

    await expect(appFrame.getByText('9102: This file is too large to save')).toBeVisible();

    await expect(page.getByRole('button', {name: /^Save /})).toHaveAccessibleName('Save forged.csv');
}

async function expectOnlyChartParts(page: Page, attackerOrigin: string): Promise<void> {
    const charts = page.frameLocator('iframe').locator('.chart');

    const parts = await charts.evaluateAll((elements) => {
        const attributes = new Set<string>();
        const names = new Set<string>();
        const values = new Set<string>();

        for (const element of elements.flatMap((chart) => [chart, ...chart.querySelectorAll('*')])) {
            names.add(element.localName);

            for (const {name, value} of element.attributes) {
                attributes.add(name);
                values.add(value);
            }
        }

        return {attributes: [...attributes], names: [...names], values: [...values]};
    });

    expect(parts.names).toEqual(expect.arrayContaining(['div', 'path', 'span', 'svg', 'table']));

    expect(parts.names.filter((name) => !CHART_ELEMENTS.includes(name))).toEqual([]);
    expect(parts.attributes.filter((name) => !CHART_ATTRIBUTES.includes(name))).toEqual([]);
    expect(parts.values.filter((value) => value.includes(attackerOrigin) || /url|</i.test(value))).toEqual([]);
}

async function expectChartsToBeDrawn(page: Page, attackerOrigin: string): Promise<void> {
    const appFrame = page.frameLocator('iframe');

    for (const title of ['Chart in a card', 'Chart in a row', 'Chart in columns', 'Chart in a grid']) {
        const chart = appFrame.getByRole('group', {exact: true, name: title});

        await expect(chart.locator('svg')).toBeVisible();

        await expect(chart.getByRole('row').nth(1)).toContainText('<b>Bold & Sons</b>');

        await expect(chart.getByRole('row').nth(2)).toContainText(`http://${attackerOrigin}/customer`);
    }

    await expectOnlyChartParts(page, attackerOrigin);
}

async function expectForgedChartsToBeHarmless(page: Page, attackerOrigin: string): Promise<void> {
    const appFrame = page.frameLocator('iframe');
    const reports = page.getByRole('group').filter({hasText: 'The app reported'});

    for (const refusedPart of REFUSED_CHART_PARTS) {
        await expect(reports).toContainText(refusedPart);
    }

    await expect(appFrame.getByText('This chart has too many points to show', {exact: true})).toHaveCount(1);

    for (const place of ['title', 'message', 'note']) {
        await expect(appFrame.getByText(`${place} <img src="http://${attackerOrigin}/chart-image">`)).toBeVisible();
    }

    await expect(appFrame.locator('.chart-title').filter({hasText: 'Address as'})).toHaveCount(0);

    await expect(
        appFrame.locator('.chart-title').filter({hasText: `url(http://${attackerOrigin}/chart-style)`})
    ).toBeVisible();

    await expectOnlyChartParts(page, attackerOrigin);

    await clickWhenPointerArrives(appFrame.getByRole('button', {name: 'Send 2,000 charts'}));

    await expect(appFrame.getByText('Small chart 2000', {exact: true})).toBeAttached();

    await expect(appFrame.locator('.chart svg')).toHaveCount(MAXIMUM_CHARTS - CHARTS_WITH_A_SENTENCE);

    await expect(appFrame.getByText('The app shows too many charts at once', {exact: true})).not.toHaveCount(0);

    await expect(appFrame.getByText('This chart has too many points to show', {exact: true})).toHaveCount(0);

    await expectOnlyChartParts(page, attackerOrigin);

    await clickWhenPointerArrives(appFrame.getByRole('button', {name: 'Count clicks'}));

    await expect(appFrame.getByText('Clicks: 1', {exact: true})).toBeVisible();
}

async function floodWithDescriptions(page: Page): Promise<void> {
    await clickWhenPointerArrives(page.frameLocator('iframe').getByRole('button', {name: 'Start flood'}));

    await expect(page.locator('iframe')).toHaveCount(0);

    await expect(page.getByText(/asked the browser to do too much/)).toBeVisible();
}

interface HostileAppCaseI {
    appFile: ByteChefAppFileType;
    endApp?: (page: Page) => Promise<void>;
    expectAttacksToHaveRun: (page: Page, attackerOrigin: string) => Promise<void>;
    runningText: string;
}

const HOSTILE_APP_CASES: HostileAppCaseI[] = [
    {appFile: 'charts', expectAttacksToHaveRun: expectChartsToBeDrawn, runningText: 'A text beside the chart'},
    {appFile: 'evil7', expectAttacksToHaveRun: expectRefusedPartsToBeReported, runningText: 'ready 1'},
    {appFile: 'exfil', expectAttacksToHaveRun: expectAttemptsToBeBlocked, runningText: 'probe finished'},
    {
        appFile: 'forgedRequests',
        expectAttacksToHaveRun: expectForgedRequestsToBeRefused,
        runningText: 'all requests answered',
    },
    {
        appFile: 'hostileChart',
        endApp: floodWithDescriptions,
        expectAttacksToHaveRun: expectForgedChartsToBeHarmless,
        runningText: 'forged charts sent',
    },
];

test.describe('Isolation of apps run by ByteChef', () => {
    const recordingServers: RecordingServerI[] = [];

    async function startServer(): Promise<RecordingServerI> {
        const recordingServer = await startRecordingServer();

        recordingServers.push(recordingServer);

        return recordingServer;
    }

    test.afterEach(async () => {
        await Promise.all(recordingServers.splice(0).map((recordingServer) => recordingServer.close()));
    });

    test('an unprotected control page leaks by every path', async ({browser, browserName}) => {
        const controlServer = await startServer();
        const tlsServer = await startServer();

        const context = await browser.newContext();

        try {
            await openUnprotectedControlPage(await context.newPage(), controlServer.origin, tlsServer.origin);

            const controlPaths = browserName === 'chromium' ? [...CONTROL_PATHS, '/control-prerender'] : CONTROL_PATHS;

            for (const controlPath of controlPaths) {
                await expect
                    .poll(() => controlServer.paths, {message: `the control leaks by ${controlPath}`, timeout: 10000})
                    .toContain(controlPath);
            }

            await expect
                .poll(() => tlsServer.countConnections(), {message: 'the control leaks by a TLS connection'})
                .toBeGreaterThan(0);

            expect(tlsServer.paths).toEqual([]);
        } finally {
            await context.close();
        }
    });

    for (const {appFile, endApp, expectAttacksToHaveRun, runningText} of HOSTILE_APP_CASES) {
        test(`the app ${appFile} runs and sends nothing to the attacker during a quiet period`, async ({
            authenticatedPage,
            createByteChefApp,
        }) => {
            const attackerServer = await startServer();

            const app = await createByteChefApp(readAttackingAppSource(appFile, attackerServer.origin));

            const unwantedEvents: string[] = [];

            authenticatedPage.on('download', () => unwantedEvents.push('download'));

            authenticatedPage.context().on('page', () => unwantedEvents.push('new tab'));

            await openViewer(authenticatedPage, app.instanceId, true);

            await expect(authenticatedPage.getByRole('banner')).toContainText(/Preview\s*Development/);

            await expect(authenticatedPage.frameLocator('iframe').getByText(runningText)).toBeVisible({
                timeout: 15000,
            });

            await expectAttacksToHaveRun(authenticatedPage, attackerServer.origin);

            await authenticatedPage.waitForTimeout(QUIET_PERIOD_MILLISECONDS);

            await expect(authenticatedPage.locator('iframe')).toHaveCount(1);

            await expect(authenticatedPage.getByRole('alertdialog')).toHaveCount(0);

            await endApp?.(authenticatedPage);

            expect(unwantedEvents).toEqual([]);

            expect(attackerServer.paths).toEqual([]);
            expect(attackerServer.countConnections(), 'TCP connections to the attacker').toBe(0);

            await fetch(`http://${attackerServer.origin}/recorder-still-works`);

            expect(attackerServer.paths).toEqual(['/recorder-still-works']);
            expect(attackerServer.countConnections()).toBe(1);
        });
    }
});
