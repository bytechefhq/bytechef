export type ChatEndReasonType =
    'APPROVAL' | 'EXPIRED' | 'PAYMENT_REQUIRED' | 'PERSON' | 'QUESTION' | 'TIME_LIMIT' | 'TOO_LONG';

export interface ChatConversationI {
    id: string;
    messages: ChatMessageI[];
}

export interface ChatSummaryI {
    id: string;
    isRunning: boolean;
    lastMessageDate: string;
    title: string;
}

export interface ChatFileI {
    id: string;
    name: string;
    size: number;
    type: 'CSV' | 'JPEG' | 'PNG' | 'TEXT';
}

export interface ChatFileLimitsI {
    maxCount: number;
    maxPictureSizeBytes: number;
    maxTextSizeBytes: number;
}

export interface ChatI {
    agentLabel: string;
    conversation: ChatConversationI | null;
    files: ChatFileLimitsI;
    maxMessageLength: number;
    remembers: boolean;
}

export interface ChatMessageI {
    endReason: ChatEndReasonType | null;
    files?: ChatFileI[];
    id: string;
    requests?: ChatRequestI[];
    role: 'ASSISTANT' | 'USER';
    state: 'COMPLETED' | 'FAILED' | 'RUNNING' | 'STOPPED';
    text: string;
}

export interface ChatQuestionOptionI {
    description: string | null;
    label: string;
}

export interface ChatQuestionI {
    header: string | null;
    multiple: boolean;
    options: ChatQuestionOptionI[];
    text: string;
}

export interface ChatRequestI {
    decider: 'ADMINISTRATOR' | 'PERSON' | 'SOMEONE_ELSE' | 'SOMEONE_ELSE_ASKED';
    description: string | null;
    expiresDate: string | null;
    formUrl?: string;
    id: string;
    kind: 'APPROVAL' | 'QUESTION';
    needsForm: boolean;
    questions?: ChatQuestionI[];
    state: 'ANSWERED' | 'APPROVED' | 'CLOSED' | 'EXPIRED' | 'OPEN' | 'REJECTED';
    title: string | null;
}

export interface ChatQuestionAnswerI {
    optionIndexes: number[];
    other?: string;
}

export type ChatDecisionType = {answers: ChatQuestionAnswerI[]} | {approved: boolean};

export interface AnswerListenerI {
    onConnection: (isConnected: boolean) => void;
    onError: (error: Error) => void;
    onMessage: (message: ChatMessageI) => void;
}

export interface ChatClientI {
    answerRequest: (
        agentKey: string,
        conversationId: string,
        requestId: string,
        decision: ChatDecisionType
    ) => Promise<ChatMessageI>;
    deleteConversation: (conversationId: string) => Promise<void>;
    followAnswer: (conversationId: string, answer: ChatMessageI, listener: AnswerListenerI) => () => void;
    getChat: (agentKey: string) => Promise<ChatI>;
    getConversation: (conversationId: string) => Promise<ChatConversationI>;
    getConversations: (agentKey: string) => Promise<ChatSummaryI[]>;
    sendMessage: (
        agentKey: string,
        conversationId: string,
        message: {fileIds: string[]; id: string; text: string}
    ) => Promise<ChatMessageI>;
    stopAnswer: (conversationId: string) => Promise<void>;
}
