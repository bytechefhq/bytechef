export const AI_HUB_PATH = '/automation/ai-hub';

export interface AiHubLocationStateI {
    aiHubPrompt?: string;
}

export const getAiHubPrompt = (locationState: unknown): string | undefined => {
    if (locationState == null || typeof locationState !== 'object') {
        return undefined;
    }

    const {aiHubPrompt} = locationState as AiHubLocationStateI;

    return typeof aiHubPrompt === 'string' && aiHubPrompt.trim() ? aiHubPrompt : undefined;
};
