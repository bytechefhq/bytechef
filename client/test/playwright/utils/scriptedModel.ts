import {randomUUID} from 'node:crypto';
import {type IncomingMessage, type ServerResponse, createServer} from 'node:http';
import {type AddressInfo} from 'node:net';

export const SCRIPTED_MODEL_NAME = 'scripted';

export const QUESTION_PROMPT = 'Ask me about the color';

const CHAT_PATH = '/api/chat';

const QUESTION_TOOL_CALL: ScriptedToolCallI = {
    arguments: {
        questions: [
            {
                header: 'Color',
                multiSelect: false,
                options: [
                    {description: 'A cold color', label: 'Blue'},
                    {description: 'A warm color', label: 'Red'},
                ],
                question: 'Which color do you want?',
            },
        ],
    },
    name: 'AskUserQuestionTool',
};

export const heardReply = (...userMessages: string[]) => `I heard: ${userMessages.join(' | ')}`;

interface ChatMessageI {
    content?: string;
    images?: string[];
    role: string;
}

interface ChatRequestI {
    messages: ChatMessageI[];
    stream?: boolean;
    tools?: Array<{function: {name: string}}>;
}

export interface ScriptedToolCallI {
    arguments: Record<string, unknown>;
    name: string;
}

export interface HeldAnswerI {
    release: () => void;
}

export interface ScriptedModelI {
    baseUrl: string;
    close: () => Promise<void>;
    countToolRequests: (path: string) => number;
    holdNextAnswer: () => HeldAnswerI;
}

const toResponseLine = (message: object, isDone: boolean) =>
    `${JSON.stringify({
        created_at: new Date().toISOString(),
        done: isDone,
        message,
        model: SCRIPTED_MODEL_NAME,
        ...(isDone && {done_reason: 'stop', eval_count: 1, prompt_eval_count: 1}),
    })}\n`;

const toHeardText = ({content = '', images = []}: ChatMessageI) =>
    images.length > 0 ? `${content} (pictures: ${images.length})` : content;

function buildReply({messages, tools}: ChatRequestI, defaultToolCall: ScriptedToolCallI) {
    const lastMessage = messages.at(-1);

    const toolCall = lastMessage?.content === QUESTION_PROMPT ? QUESTION_TOOL_CALL : defaultToolCall;

    if (lastMessage?.role === 'tool') {
        return {content: `The tool answered: ${lastMessage.content ?? ''}`, role: 'assistant'};
    }

    const toolOffered = (tools ?? []).some((tool) => tool.function.name === toolCall.name);

    if (!toolOffered) {
        const userMessages = messages.filter((message) => message.role === 'user');

        return {content: heardReply(...userMessages.map(toHeardText)), role: 'assistant'};
    }

    return {content: '', role: 'assistant', tool_calls: [{function: toolCall, id: `call_${randomUUID()}`}]};
}

export async function startScriptedModel(toolCall: ScriptedToolCallI): Promise<ScriptedModelI> {
    const toolRequestPaths: string[] = [];

    let heldAnswer: Promise<void> | undefined;

    const server = createServer((incomingMessage: IncomingMessage, serverResponse: ServerResponse) => {
        const bodyChunks: Buffer[] = [];

        incomingMessage.on('data', (bodyChunk: Buffer) => bodyChunks.push(bodyChunk));

        incomingMessage.on('end', () => {
            const path = incomingMessage.url ?? '';

            if (path !== CHAT_PATH) {
                toolRequestPaths.push(path);

                serverResponse.writeHead(200, {'Content-Type': 'application/json'});
                serverResponse.end('{"status":"ordered"}');

                return;
            }

            const chatRequest = JSON.parse(Buffer.concat(bodyChunks).toString('utf8')) as ChatRequestI;

            serverResponse.writeHead(200, {
                'Content-Type': chatRequest.stream ? 'application/x-ndjson' : 'application/json',
            });

            const reply = buildReply(chatRequest, toolCall);

            if (!heldAnswer || !chatRequest.stream) {
                serverResponse.end(toResponseLine(reply, true));

                return;
            }

            const firstPieceLength = reply.content.indexOf(':') + 1;

            serverResponse.write(toResponseLine({...reply, content: reply.content.slice(0, firstPieceLength)}, false));

            heldAnswer.then(() =>
                serverResponse.end(toResponseLine({...reply, content: reply.content.slice(firstPieceLength)}, true))
            );

            heldAnswer = undefined;
        });
    });

    await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));

    const {port} = server.address() as AddressInfo;

    return {
        baseUrl: `http://127.0.0.1:${port}`,
        close: () =>
            new Promise<void>((resolve) => {
                server.close(() => resolve());

                server.closeAllConnections();
            }),
        countToolRequests: (path) => toolRequestPaths.filter((toolRequestPath) => toolRequestPath === path).length,
        holdNextAnswer: () => {
            let release = () => {};

            heldAnswer = new Promise<void>((resolve) => {
                release = resolve;
            });

            return {release};
        },
    };
}
