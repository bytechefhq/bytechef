import {type JourneyStepStatusType} from '@/components/JourneySteps/JourneySteps';

export type AutomationAiTrackStepIdType = 'aiHub' | 'aiProvider' | 'mcp';

interface GetAutomationAiTrackStepStatusesProps {
    aiHubUsed: boolean;
    aiProviderReady: boolean;
    mcpAvailable: boolean;
    mcpUsed: boolean;
}

export default function getAutomationAiTrackStepStatuses({
    aiHubUsed,
    aiProviderReady,
    mcpAvailable,
    mcpUsed,
}: GetAutomationAiTrackStepStatusesProps): Record<AutomationAiTrackStepIdType, JourneyStepStatusType> {
    const mcp = mcpUsed ? 'complete' : 'current';
    const aiProvider = aiProviderReady ? 'complete' : 'current';

    if (aiHubUsed) {
        return {aiHub: 'complete', aiProvider, mcp};
    }

    if (!aiProviderReady) {
        return {aiHub: 'upcoming', aiProvider, mcp};
    }

    return {aiHub: mcpUsed || !mcpAvailable ? 'current' : 'upcoming', aiProvider, mcp};
}
