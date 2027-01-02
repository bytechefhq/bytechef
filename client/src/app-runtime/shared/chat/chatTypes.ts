export type ChatEndReasonType = 'APPROVAL' | 'PAYMENT_REQUIRED' | 'PERSON' | 'QUESTION' | 'TIME_LIMIT' | 'TOO_LONG';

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
    role: 'ASSISTANT' | 'USER';
    state: 'COMPLETED' | 'FAILED' | 'RUNNING' | 'STOPPED';
    text: string;
}

export interface AnswerListenerI {
    onConnection: (isConnected: boolean) => void;
    onError: (error: Error) => void;
    onMessage: (message: ChatMessageI) => void;
}

export interface ChatClientI {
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
