import {CallError} from '../../shared/chat/callErrors';
import {getErrorText as getSharedErrorText} from '../../shared/chat/chatTexts';

interface ChatErrorContextI {
    agentKey: string;
    isPreview: boolean;
    maxMessageLength?: number;
}

export function getErrorText(error: unknown, {agentKey, isPreview, maxMessageLength}: ChatErrorContextI) {
    const code = isPreview && error instanceof CallError ? error.code : undefined;

    if (code === 'APP_AGENT_NOT_FOUND') {
        return `The app asks for the agent "${agentKey}", which is not among its confirmed agents.`;
    }

    if (code === 'APP_AGENT_UNAVAILABLE') {
        return 'This agent cannot run yet. Deploy its project first.';
    }

    return getSharedErrorText(error, maxMessageLength);
}
