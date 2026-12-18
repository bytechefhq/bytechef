import {type FrameLocator, type Page} from '@playwright/test';

import {type McpToolCallResultI} from './mcpClient';

const MCP_APP_FRAME_TITLE = 'MCP App';

export async function renderMcpApp(
    page: Page,
    html: string,
    toolArguments: Record<string, unknown>,
    toolResult: McpToolCallResultI
): Promise<FrameLocator> {
    await page.goto('about:blank');

    await page.evaluate(
        ({frameTitle, html, toolArguments, toolResult}) => {
            const frame = document.createElement('iframe');

            frame.title = frameTitle;
            frame.setAttribute('sandbox', 'allow-scripts');
            frame.style.cssText = 'border: 0; height: 700px; width: 1100px;';

            const post = (message: Record<string, unknown>) =>
                frame.contentWindow?.postMessage({jsonrpc: '2.0', ...message}, '*');

            window.addEventListener('message', ({data, source}) => {
                if (source !== frame.contentWindow) {
                    return;
                }

                if (data.method === 'ui/initialize') {
                    post({
                        id: data.id,
                        result: {
                            hostCapabilities: {},
                            hostContext: {},
                            hostInfo: {name: 'bytechef-playwright', version: '1.0.0'},
                            protocolVersion: data.params.protocolVersion,
                        },
                    });
                } else if (data.method === 'ui/notifications/initialized') {
                    post({method: 'ui/notifications/tool-input', params: {arguments: toolArguments}});
                    post({method: 'ui/notifications/tool-result', params: toolResult});
                }
            });

            frame.srcdoc = html;

            document.body.replaceChildren(frame);
        },
        {frameTitle: MCP_APP_FRAME_TITLE, html, toolArguments, toolResult}
    );

    return page.frameLocator(`iframe[title="${MCP_APP_FRAME_TITLE}"]`);
}
