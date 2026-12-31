import type {components} from '../generated/openapi';

export type JsonSchema = Record<string, unknown>;

export type AppBinding = components['schemas']['AppBinding'];

export type AppApiCollection = components['schemas']['AppApiCollection'];

export type AppApiEndpoint = components['schemas']['AppApiEndpoint'];

export type AppContext = components['schemas']['AppContext'];

export type AppCurrentUser = components['schemas']['AppCurrentUser'];

export type AppUserAuthMode = AppContext['userAuthMode'];

export type AppAction = Omit<components['schemas']['AppAction'], 'inputSchema'> & {inputSchema: JsonSchema};

export type AppTool = Omit<components['schemas']['AppTool'], 'parameters'> & {parameters: JsonSchema};

export type ProxyBody = string | ArrayBuffer | ArrayBufferView | Record<string, unknown> | unknown[];

export type ProxyRequest = Omit<components['schemas']['ProxyRequest'], 'body' | 'bodyEncoding' | 'contentType'> & {
    body?: ProxyBody;
    contentType?: string;
};

export interface ProxyResult {
    body: string | null;
    bodyEncoding: 'BASE64' | 'UTF8';
    bytes(): Uint8Array;
    headers: Record<string, string[]>;
    json<T = unknown>(): T;
    status: number;
    text(): string;
}

export type WorkflowRunStatus = components['schemas']['WorkflowRunStatus'];

export type AppWorkflow = Omit<components['schemas']['AppWorkflow'], 'inputSchema' | 'outputSchema'> & {
    inputSchema: JsonSchema | null;
    outputSchema: JsonSchema | null;
};

export type WorkflowRun = components['schemas']['WorkflowRun'];

export type RowId = number | string;

export type AppTable = components['schemas']['AppTable'];

type WithOptional<T, K extends keyof T> = Omit<T, K> & Partial<Pick<T, K>>;

export type TableQuery = WithOptional<components['schemas']['AppTableQuery'], 'limit' | 'offset'>;

export type TableSummaryQuery = WithOptional<components['schemas']['AppTableSummaryQuery'], 'limit'>;

export type TableOptionsQuery = WithOptional<components['schemas']['AppTableOptionsQuery'], 'limit' | 'offset'>;

/** A row: its `id` and the columns the app may read. An id or a number JavaScript cannot hold exactly is text. */
export type TableRow = Record<string, unknown> & {id: RowId};

export type TablePage = Omit<components['schemas']['AppTablePage'], 'rows' | 'total'> & {
    rows: TableRow[];
    total: number;
};

export type TableSummary = components['schemas']['AppTableSummary'];

export type TableOption = Omit<components['schemas']['AppTableOption'], 'id'> & {id: RowId};

export type TableOptions = Omit<components['schemas']['AppTableOptions'], 'options'> & {options: TableOption[]};

/** What a File column of a row holds. Show a file in a page only when `isPicture` is true, never by its `type`. */
export interface TableFile {
    id: RowId;
    isPicture: boolean;
    name: string;
    size: number;
    type: string;
}

/** A file that no row has yet. As the value of a File column it goes into the row of an insert or an update. */
export type TableFileUpload = components['schemas']['AppFileUpload'];

/** An agent of the app and the last conversation the signed-in person had with it. */
export type AgentChat = components['schemas']['AppChat'];

/** A file of a chat. `id` goes into `fileIds` of a message. */
export type AgentFile = components['schemas']['AppChatFile'];

export type AgentConversation = components['schemas']['AppConversation'];

export type AgentConversationSummary = components['schemas']['AppConversationSummary'];

/** A message of the person or an answer of the agent. The `text` of an answer comes from an AI model, so never show it as HTML. */
export type AgentMessage = components['schemas']['AppConversationMessage'];

export type AgentMessageInput = components['schemas']['AppMessageInput'];

/** The decision of the person about an approval, or their answers to questions. Never both. */
export type AgentRequestDecision = components['schemas']['AppRequestDecisionInput'];
