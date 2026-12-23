import {type Page, expect} from '@playwright/test';
import {type IncomingMessage, type ServerResponse, createServer} from 'node:http';
import {type AddressInfo} from 'node:net';

import {readXsrfToken} from './aiHubUtils';
import {type AiProviderCatalogType} from './copilotUtils';
import {SCRIPTED_EMBEDDING_MODEL_NAME, answerEmbed} from './scriptedEmbeddings';
import {type ScriptedToolCallI} from './scriptedModel';

const AI_PROVIDERS_PATH = '/api/platform/internal/ai-providers';

const OLLAMA_PROVIDER_NAME = 'Ollama';

const PROVIDER_LOCK_PORT = 11940;

const PROVIDER_LOCK_RETRY_MILLIS = 250;

const SCRIPTED_MODEL_NAME = 'scripted-model:latest';

export const TOOL_SEARCH_TOOL_NAME = 'toolSearchTool';

export const SCRIPTED_MODEL_SELECTION = {model: SCRIPTED_MODEL_NAME, provider: 'ai.provider.ollama'};

export const SCRIPTED_PROVIDER_CATALOG: AiProviderCatalogType = [
    {
        componentName: 'ollama',
        enabled: true,
        icon: null,
        key: SCRIPTED_MODEL_SELECTION.provider,
        models: [
            {
                label: SCRIPTED_MODEL_NAME,
                name: SCRIPTED_MODEL_NAME,
                supportsReasoningEffort: false,
                supportsReasoningEffortOff: false,
            },
        ],
        name: OLLAMA_PROVIDER_NAME,
        reasoningEffortLevels: [],
        supportsModelById: false,
    },
];

interface ChatMessageI {
    content?: string;
    role: string;
}

export interface ChatRequestI {
    messages: ChatMessageI[];
    stream?: boolean;
    tools?: Array<{function: {name: string}}>;
}

interface AiProviderI {
    apiKey?: string;
    enabled?: boolean;
    id: number;
    name: string;
    url?: string;
}

interface PendingAnswerI {
    requestText?: string;
    text: string;
}

export interface ScriptedHubModelI {
    agentRequests: () => string[];
    answerWith: (text: string, requestText?: string) => void;
    baseUrl: string;
    callTools: (...toolCalls: ScriptedToolCallI[]) => void;
    callToolsTogether: (...toolCalls: ScriptedToolCallI[]) => void;
    close: () => Promise<void>;
    holdAnswer: (userMessage: string) => () => void;
    lastMessage: () => string;
    offeredToolNames: () => string[];
    plainRequests: () => string[];
    setEmbeddingAvailable: (available: boolean) => void;
    toolResults: () => string[];
}

const toRequestContent = (chatRequest: ChatRequestI) =>
    chatRequest.messages.map((message) => message.content ?? '').join('\n');

export async function startScriptedHubModel(
    answerAgent?: (chatRequest: ChatRequestI) => ScriptedToolCallI[] | string
): Promise<ScriptedHubModelI> {
    const chatRequests: ChatRequestI[] = [];
    const heldAnswers = new Map<string, Promise<void>>();
    const pendingAnswers: PendingAnswerI[] = [];
    const pendingToolCalls: ScriptedToolCallI[][] = [];
    const plainRequests: string[] = [];

    const takeAnswer = (requestContent: string) => {
        const answerIndex = pendingAnswers.findIndex(
            ({requestText}) => requestText === undefined || requestContent.includes(requestText)
        );

        return answerIndex === -1 ? undefined : pendingAnswers.splice(answerIndex, 1)[0].text;
    };

    let embeddingAvailable = true;

    const answerChat = async (chatRequest: ChatRequestI, serverResponse: ServerResponse) => {
        const agentRequest = (chatRequest.tools ?? []).length > 0;

        const requestContent = toRequestContent(chatRequest);

        const lastUserMessage = chatRequest.messages.findLast((message) => message.role === 'user')?.content ?? '';

        const heldAnswer = [...heldAnswers].find(([userMessage]) => lastUserMessage.includes(userMessage))?.[1];

        if (agentRequest && heldAnswer) {
            await heldAnswer;
        }

        if (agentRequest) {
            chatRequests.push(chatRequest);
        } else {
            plainRequests.push(requestContent);
        }

        const agentAnswer = agentRequest ? (answerAgent?.(chatRequest) ?? pendingToolCalls.shift()) : undefined;

        const toolCalls = typeof agentAnswer === 'string' ? undefined : agentAnswer;
        const answerText =
            (typeof agentAnswer === 'string' ? agentAnswer : undefined) ??
            (agentRequest ? undefined : takeAnswer(requestContent)) ??
            'Done.';

        const answer = {
            created_at: new Date().toISOString(),
            done: true,
            done_reason: 'stop',
            eval_count: 1,
            eval_duration: 1,
            load_duration: 1,
            message: toolCalls
                ? {content: '', role: 'assistant', tool_calls: toolCalls.map((toolCall) => ({function: toolCall}))}
                : {content: answerText, role: 'assistant'},
            model: SCRIPTED_MODEL_NAME,
            prompt_eval_count: 1,
            prompt_eval_duration: 1,
            total_duration: 1,
        };

        serverResponse.setHeader('Content-Type', chatRequest.stream ? 'application/x-ndjson' : 'application/json');

        if (chatRequest.stream) {
            const {created_at, message, model} = answer;

            serverResponse.write(`${JSON.stringify({created_at, done: false, message, model})}\n`);

            serverResponse.end(`${JSON.stringify({...answer, message: {content: '', role: 'assistant'}})}\n`);
        } else {
            serverResponse.end(JSON.stringify(answer));
        }
    };

    const server = createServer((incomingMessage: IncomingMessage, serverResponse: ServerResponse) => {
        const bodyChunks: Buffer[] = [];

        incomingMessage.on('data', (bodyChunk: Buffer) => bodyChunks.push(bodyChunk));

        incomingMessage.on('end', () => {
            if (incomingMessage.url === '/api/chat') {
                void answerChat(JSON.parse(Buffer.concat(bodyChunks).toString('utf8')) as ChatRequestI, serverResponse);

                return;
            }

            if (incomingMessage.url === '/api/embed' && embeddingAvailable) {
                answerEmbed(JSON.parse(Buffer.concat(bodyChunks).toString('utf8')), serverResponse);

                return;
            }

            if (incomingMessage.url === '/api/tags') {
                serverResponse.setHeader('Content-Type', 'application/json');

                serverResponse.end(
                    JSON.stringify({
                        models: [
                            {
                                capabilities: ['completion', 'tools'],
                                model: SCRIPTED_MODEL_NAME,
                                name: SCRIPTED_MODEL_NAME,
                            },
                            {
                                capabilities: ['embedding'],
                                model: SCRIPTED_EMBEDDING_MODEL_NAME,
                                name: SCRIPTED_EMBEDDING_MODEL_NAME,
                            },
                        ],
                    })
                );

                return;
            }

            serverResponse.writeHead(404);

            serverResponse.end();
        });
    });

    server.keepAliveTimeout = 0;

    await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));

    const {port} = server.address() as AddressInfo;

    return {
        agentRequests: () => chatRequests.map((chatRequest) => toRequestContent(chatRequest)),
        answerWith: (text, requestText) => pendingAnswers.push({requestText, text}),
        baseUrl: `http://127.0.0.1:${port}`,
        callTools: (...toolCalls) => pendingToolCalls.push(...toolCalls.map((toolCall) => [toolCall])),
        callToolsTogether: (...toolCalls) => pendingToolCalls.push(toolCalls),
        close: () =>
            new Promise<void>((resolve) => {
                server.close(() => resolve());

                server.closeAllConnections();
            }),
        holdAnswer: (userMessage) => {
            let releaseAnswer: () => void = () => undefined;

            heldAnswers.set(
                userMessage,
                new Promise<void>((resolve) => {
                    releaseAnswer = resolve;
                })
            );

            return () => releaseAnswer();
        },
        lastMessage: () => chatRequests.at(-1)?.messages.at(-1)?.content ?? '',
        offeredToolNames: () => (chatRequests.at(-1)?.tools ?? []).map((tool) => tool.function.name),
        plainRequests: () => [...plainRequests],
        setEmbeddingAvailable: (available) => {
            embeddingAvailable = available;
        },
        toolResults: () =>
            (chatRequests.at(-1)?.messages ?? [])
                .filter((message) => message.role === 'tool')
                .map((message) => message.content ?? ''),
    };
}

async function acquireProviderLock(): Promise<() => Promise<void>> {
    for (;;) {
        const lockServer = createServer();

        const acquired = await new Promise<boolean>((resolve, reject) => {
            lockServer.once('error', (error: NodeJS.ErrnoException) =>
                error.code === 'EADDRINUSE' ? resolve(false) : reject(error)
            );

            lockServer.listen(PROVIDER_LOCK_PORT, '127.0.0.1', () => resolve(true));
        });

        if (acquired) {
            return () => new Promise<void>((resolve) => lockServer.close(() => resolve()));
        }

        await new Promise((resolve) => setTimeout(resolve, PROVIDER_LOCK_RETRY_MILLIS));
    }
}

export async function pointOllamaAt(
    page: Page,
    url: string,
    ...environmentIds: number[]
): Promise<() => Promise<void>> {
    const releaseProviderLock = await acquireProviderLock();

    const restoreProviders: Array<() => Promise<void>> = [];

    const restore = async () => {
        try {
            for (const restoreProvider of restoreProviders.reverse()) {
                await restoreProvider();
            }
        } finally {
            await releaseProviderLock();
        }
    };

    try {
        for (const environmentId of new Set(environmentIds)) {
            restoreProviders.push(await saveOllamaUrl(page, url, environmentId));
        }

        return restore;
    } catch (error) {
        await restore();

        throw error;
    }
}

async function saveOllamaUrl(page: Page, url: string, environmentId: number): Promise<() => Promise<void>> {
    const options = {headers: {'X-XSRF-TOKEN': await readXsrfToken(page)}, params: {environment: environmentId}};

    const providersResponse = await page.request.get(AI_PROVIDERS_PATH, options);

    expect(providersResponse.ok(), `AI providers answered ${providersResponse.status()}`).toBe(true);

    const providers = (await providersResponse.json()) as AiProviderI[];

    const storedProvider = providers.find((provider) => provider.name === OLLAMA_PROVIDER_NAME);

    if (!storedProvider) {
        throw new Error('The server has no Ollama provider');
    }

    const providerPath = `${AI_PROVIDERS_PATH}/${storedProvider.id}`;

    const saveProvider = async (providerUrl: string, enabled: boolean) => {
        const updateResponse = await page.request.patch(providerPath, {...options, data: {url: providerUrl}});
        const enableResponse = await page.request.patch(`${providerPath}/enable/${enabled}`, options);

        expect(updateResponse.ok() && enableResponse.ok(), 'The Ollama provider was not saved').toBe(true);
    };

    const restoreProvider = async () => {
        if (storedProvider.url || storedProvider.apiKey || storedProvider.enabled) {
            await saveProvider(storedProvider.url ?? '', !!storedProvider.enabled);

            return;
        }

        const deleteResponse = await page.request.delete(providerPath, options);

        expect(deleteResponse.ok(), 'The Ollama provider was not removed').toBe(true);
    };

    await saveProvider(url, true);

    return restoreProvider;
}
