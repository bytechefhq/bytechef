import {type IncomingMessage, type ServerResponse, createServer} from 'node:http';
import {type AddressInfo} from 'node:net';

const MCP_PATH = '/mcp';

export const READ_TOOL_NAME = 'list_pages';

export const WRITE_TOOL_NAME = 'create_page';

const TOOLS = [
    {
        annotations: {readOnlyHint: true},
        description: 'Lists the pages.',
        inputSchema: {properties: {}, type: 'object'},
        name: READ_TOOL_NAME,
        title: 'List pages',
    },
    {
        description: 'Creates a page.',
        inputSchema: {properties: {title: {type: 'string'}}, type: 'object'},
        name: WRITE_TOOL_NAME,
        title: 'Create page',
    },
];

interface JsonRpcRequestI {
    id?: number | string;
    method: string;
    params?: {name?: string; protocolVersion?: string};
}

export interface ScriptedMcpServerI {
    close: () => Promise<void>;
    countToolCalls: (toolName: string) => number;
    url: string;
}

function buildResult({method, params}: JsonRpcRequestI): Record<string, unknown> {
    if (method === 'initialize') {
        return {
            capabilities: {tools: {}},
            protocolVersion: params?.protocolVersion,
            serverInfo: {name: 'scripted', version: '1.0.0'},
        };
    }

    if (method === 'tools/list') {
        return {tools: TOOLS};
    }

    if (method === 'tools/call') {
        return {content: [{text: `${params?.name} done`, type: 'text'}], isError: false};
    }

    return {};
}

export async function startScriptedMcpServer(): Promise<ScriptedMcpServerI> {
    const calledToolNames: string[] = [];

    const server = createServer((incomingMessage: IncomingMessage, serverResponse: ServerResponse) => {
        const bodyChunks: Buffer[] = [];

        incomingMessage.on('data', (bodyChunk: Buffer) => bodyChunks.push(bodyChunk));

        incomingMessage.on('end', () => {
            if (incomingMessage.method !== 'POST') {
                serverResponse.writeHead(405);
                serverResponse.end();

                return;
            }

            const request = JSON.parse(Buffer.concat(bodyChunks).toString('utf8')) as JsonRpcRequestI;

            if (request.id === undefined) {
                serverResponse.writeHead(202);
                serverResponse.end();

                return;
            }

            if (request.method === 'tools/call') {
                calledToolNames.push(request.params?.name ?? '');
            }

            serverResponse.writeHead(200, {'Content-Type': 'application/json'});
            serverResponse.end(JSON.stringify({id: request.id, jsonrpc: '2.0', result: buildResult(request)}));
        });
    });

    await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));

    const {port} = server.address() as AddressInfo;

    return {
        close: () =>
            new Promise<void>((resolve) => {
                server.close(() => resolve());

                server.closeAllConnections();
            }),
        countToolCalls: (toolName) => calledToolNames.filter((calledToolName) => calledToolName === toolName).length,
        url: `http://127.0.0.1:${port}${MCP_PATH}`,
    };
}
