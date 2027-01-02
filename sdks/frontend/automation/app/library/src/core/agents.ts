import type {CallOptions} from './connections';
import {FILE_TIMEOUT_MS, toFileNameHeaders, toFileResponse, type UploadFileOptions} from './fileCalls';
import {encodePathSegment} from './paths';
import type {Requester} from './request';
import {expectArray, expectObject, invalidResponse} from './response';
import type {
    AgentChat,
    AgentConversation,
    AgentConversationSummary,
    AgentFile,
    AgentMessage,
    AgentMessageInput,
    AgentRequestDecision,
} from './types';

/**
 * The chat with the agents bound to the app. Every conversation belongs to the signed-in person, so the client needs a
 * `userToken`; without one a call throws `APP_USER_REQUIRED`.
 */
export interface AgentsApi {
    /**
     * Answers an open request of the running answer, which goes on then. Only a request with the decider `PERSON` that needs no
     * form can be answered here.
     */
    answerRequest(
        agentKey: string,
        conversationId: string,
        requestId: string,
        decision: AgentRequestDecision,
        options?: CallOptions
    ): Promise<AgentMessage>;
    deleteConversation(agentKey: string, conversationId: string, options?: CallOptions): Promise<void>;
    /** Deletes a file that no message has taken yet. */
    deleteFile(agentKey: string, fileId: string, options?: CallOptions): Promise<void>;
    /** The agent and the last conversation with it, or `null` for the conversation when there is none. */
    getChat(agentKey: string, options?: CallOptions): Promise<AgentChat>;
    getConversation(agentKey: string, conversationId: string, options?: CallOptions): Promise<AgentConversation>;
    /** Resolves with the whole file as an attachment, whose headers a route has to pass on. */
    getFile(agentKey: string, fileId: string, options?: CallOptions): Promise<Response>;
    /** The last 50 conversations, the newest first. */
    listConversations(agentKey: string, options?: CallOptions): Promise<AgentConversationSummary[]>;
    /**
     * Follows the last answer as an event stream, which starts with the text so far. Only `signal`, or cancelling the
     * stream, ends it before the answer does.
     */
    openEvents(agentKey: string, conversationId: string, options?: CallOptions): Promise<ReadableStream<Uint8Array>>;
    /**
     * Starts the answer of the agent and resolves with it while its text is still empty. A new UUID as `conversationId`
     * starts a conversation. The same `clientMessageId` again gives the same answer and does not run the agent again.
     */
    sendMessage(
        agentKey: string,
        conversationId: string,
        message: AgentMessageInput,
        options?: CallOptions
    ): Promise<AgentMessage>;
    /** Stops the running answer, whose text so far stays. Does nothing without one. */
    stopAnswer(agentKey: string, conversationId: string, options?: CallOptions): Promise<void>;
    /** Stores a JPEG or PNG picture or a text file for a message, which names it in `fileIds`. */
    uploadFile(agentKey: string, file: Blob, options?: UploadFileOptions): Promise<AgentFile>;
}

const EVENT_STREAM_TYPE = 'text/event-stream';

const PATH_HELP =
    "The key of an agent and the id of a conversation, a request or a file must be a text, and none may be empty, '.' or '..'";

function agentPath(agentKey: string): string {
    return `/agents/${encodePathSegment(agentKey, PATH_HELP)}`;
}

function conversationPath(agentKey: string, conversationId: string): string {
    return `${agentPath(agentKey)}/conversations/${encodePathSegment(conversationId, PATH_HELP)}`;
}

function filePath(agentKey: string, fileId: string): string {
    return `${agentPath(agentKey)}/files/${encodePathSegment(fileId, PATH_HELP)}`;
}

function isEventStream(headers: Record<string, string> | undefined): boolean {
    const [type = ''] = (headers?.['content-type'] ?? '').split(';');

    return type.trim().toLowerCase() === EVENT_STREAM_TYPE;
}

export function createAgentsApi(request: Requester): AgentsApi {
    return {
        async answerRequest(agentKey, conversationId, requestId, decision, {signal} = {}) {
            const path = `${conversationPath(agentKey, conversationId)}/requests/${encodePathSegment(requestId, PATH_HELP)}/answer`;

            return expectObject<AgentMessage>(await request({body: decision, method: 'POST', path, signal}), path);
        },

        async deleteConversation(agentKey, conversationId, {signal} = {}) {
            await request({method: 'DELETE', path: conversationPath(agentKey, conversationId), signal});
        },

        async deleteFile(agentKey, fileId, {signal} = {}) {
            await request({method: 'DELETE', path: filePath(agentKey, fileId), signal});
        },

        async getChat(agentKey, {signal} = {}) {
            const path = `${agentPath(agentKey)}/chat`;

            return expectObject<AgentChat>(await request({method: 'GET', path, signal}), path);
        },

        async getConversation(agentKey, conversationId, {signal} = {}) {
            const path = conversationPath(agentKey, conversationId);

            return expectObject<AgentConversation>(await request({method: 'GET', path, signal}), path);
        },

        async getFile(agentKey, fileId, {signal} = {}) {
            const path = filePath(agentKey, fileId);

            return toFileResponse(
                await request<ArrayBuffer>({
                    method: 'GET',
                    minTimeoutMs: FILE_TIMEOUT_MS,
                    path,
                    response: 'bytes',
                    signal,
                }),
                path
            );
        },

        async listConversations(agentKey, {signal} = {}) {
            const path = `${agentPath(agentKey)}/conversations`;

            return expectArray<AgentConversationSummary>(await request({method: 'GET', path, signal}), path);
        },

        async openEvents(agentKey, conversationId, {signal} = {}) {
            const path = `${conversationPath(agentKey, conversationId)}/events`;
            const {data, headers, status} = await request<ReadableStream<Uint8Array> | null>({
                headers: {accept: EVENT_STREAM_TYPE},
                method: 'GET',
                path,
                response: 'stream',
                signal,
            });

            if (data === null || !isEventStream(headers)) {
                data?.cancel().catch(() => undefined);

                throw invalidResponse(status, path, 'an event stream');
            }

            return data;
        },

        async sendMessage(agentKey, conversationId, {clientMessageId, fileIds = [], text}, {signal} = {}) {
            const body = {clientMessageId, text, ...(fileIds.length > 0 && {fileIds})};
            const path = `${conversationPath(agentKey, conversationId)}/messages`;

            return expectObject<AgentMessage>(await request({body, method: 'POST', path, signal}), path);
        },

        async stopAnswer(agentKey, conversationId, {signal} = {}) {
            await request({method: 'POST', path: `${conversationPath(agentKey, conversationId)}/stop`, signal});
        },

        async uploadFile(agentKey, file, {name, signal} = {}) {
            const headers = toFileNameHeaders(file, name);
            const path = `${agentPath(agentKey)}/files`;
            const result = await request({
                bytes: file,
                headers,
                method: 'POST',
                minTimeoutMs: FILE_TIMEOUT_MS,
                path,
                signal,
            });
            const agentFile = expectObject<AgentFile>(result, path);

            if (typeof agentFile.id !== 'string' || agentFile.id === '') {
                throw invalidResponse(result.status, path, 'a file with its id');
            }

            return agentFile;
        },
    };
}
