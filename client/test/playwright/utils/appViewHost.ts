import {type Frame, type FrameLocator, type Page, expect} from '@playwright/test';

import {type McpClient, type McpToolCallResultI} from './mcpClient';

const APP_VIEW_URI = 'ui://bytechef/app-viewer';
const HOST_ADDRESS = 'https://claude-host.test/';
const VIEW_TITLE = 'App in Claude';

export interface HostRequestI {
    method: string;
    params?: {arguments?: Record<string, unknown>; name?: string; [key: string]: unknown};
}

export interface AppViewHostI {
    openedResult: McpToolCallResultI;
    openInSameView: (appId: number) => Promise<void>;
    requests: HostRequestI[];
    view: FrameLocator;
}

interface OpenAppViewProps {
    appId: number;
    mcpClient: McpClient;
    page: Page;
    theme?: 'dark' | 'light';
}

export async function openAppView({
    appId,
    mcpClient,
    page,
    theme = 'light',
}: OpenAppViewProps): Promise<AppViewHostI | undefined> {
    if (!(await mcpClient.listResourceUris()).includes(APP_VIEW_URI)) {
        return undefined;
    }

    const resource = await mcpClient.readResource(APP_VIEW_URI);

    expect(resource?.mimeType).toContain('text/html');

    const openedResult = await mcpClient.callTool('openApp', {appId});

    const requests: HostRequestI[] = [];

    await page.exposeFunction('answerView', async ({method, params}: HostRequestI) => {
        requests.push({method, params});

        return method === 'tools/call' ? mcpClient.callTool(params!.name!, params!.arguments ?? {}) : {};
    });

    await page.route(HOST_ADDRESS, (route) =>
        route.fulfill({body: '<!doctype html><body></body>', contentType: 'text/html'})
    );

    await page.goto(HOST_ADDRESS);

    await page.evaluate(
        ({html, openedResult, theme, title}) => {
            const frame = document.createElement('iframe');

            frame.title = title;
            frame.setAttribute('sandbox', 'allow-scripts');
            frame.style.cssText = 'border: 0; height: 600px; width: 760px;';

            const post = (message: Record<string, unknown>) =>
                frame.contentWindow?.postMessage({jsonrpc: '2.0', ...message}, '*');

            const {answerView} = window as unknown as {answerView: (request: unknown) => Promise<unknown>};

            window.addEventListener('message', async ({data, source}) => {
                if (source !== frame.contentWindow) {
                    return;
                }

                const {id, method, params} = data;

                if (method === 'ui/initialize') {
                    post({
                        id,
                        result: {
                            hostCapabilities: {},
                            hostContext: {theme},
                            hostInfo: {name: 'bytechef-playwright', version: '1.0.0'},
                            protocolVersion: params.protocolVersion,
                        },
                    });
                } else if (method === 'ui/notifications/initialized') {
                    post({method: 'ui/notifications/tool-result', params: openedResult});
                } else if (id === undefined) {
                    void answerView({method, params});
                } else {
                    try {
                        post({id, result: await answerView({method, params})});
                    } catch (error) {
                        post({error: {code: -32000, message: String(error)}, id});
                    }
                }
            });

            frame.srcdoc = html;

            document.body.replaceChildren(frame);
        },
        {html: resource!.text!, openedResult, theme, title: VIEW_TITLE}
    );

    const openInSameView = async (nextAppId: number) => {
        const nextResult = await mcpClient.callTool('openApp', {appId: nextAppId});

        await page.evaluate(
            ({params, title}) =>
                document
                    .querySelector<HTMLIFrameElement>(`iframe[title="${title}"]`)
                    ?.contentWindow?.postMessage({jsonrpc: '2.0', method: 'ui/notifications/tool-result', params}, '*'),
            {params: nextResult, title: VIEW_TITLE}
        );
    };

    return {openInSameView, openedResult, requests, view: page.frameLocator(`iframe[title="${VIEW_TITLE}"]`)};
}

export function getToolNames(requests: HostRequestI[]): string[] {
    return [...new Set(requests.map(({method, params}) => params?.name ?? method))].sort();
}

export function getAppFrame(page: Page): Frame {
    const appFrame = page.frames().find((frame) => frame.parentFrame()?.parentFrame() === page.mainFrame());

    expect(appFrame, 'the app runs in a frame of its own').toBeTruthy();

    return appFrame!;
}
