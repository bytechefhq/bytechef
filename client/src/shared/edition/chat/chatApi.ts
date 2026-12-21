export interface OpenChatParamsI {
    title: string;
    workflowExecutionId: string;
}

export interface ChatApiI {
    useOpenChat: () => ((params: OpenChatParamsI) => void) | null;
}

const noopChatApi: ChatApiI = {
    useOpenChat: () => null,
};

let chatApi: ChatApiI = noopChatApi;

export function registerChatApi(api: ChatApiI) {
    chatApi = api;
}

export function getChatApi(): ChatApiI {
    return chatApi;
}
