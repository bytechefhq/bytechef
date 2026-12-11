import {type JourneyStepStatusType} from '@/components/JourneySteps/JourneySteps';

export type AutomationAiTrackStepIdType = 'aiHub' | 'mcp';

interface GetAutomationAiTrackStepStatusesProps {
    aiHubUsed: boolean;
    mcpAvailable: boolean;
    mcpUsed: boolean;
}

export default function getAutomationAiTrackStepStatuses({
    aiHubUsed,
    mcpAvailable,
    mcpUsed,
}: GetAutomationAiTrackStepStatusesProps): Record<AutomationAiTrackStepIdType, JourneyStepStatusType> {
    if (aiHubUsed) {
        return {aiHub: 'complete', mcp: mcpUsed ? 'complete' : 'current'};
    }

    return {aiHub: mcpUsed || !mcpAvailable ? 'current' : 'upcoming', mcp: mcpUsed ? 'complete' : 'current'};
}
