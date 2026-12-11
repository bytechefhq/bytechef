import Button from '@/components/Button/Button';
import StepDoneText from '@/components/GettingStarted/StepDoneText';
import JourneySteps, {JourneyStepI} from '@/components/JourneySteps/JourneySteps';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import {useManagementMcpServerCanonicalUrlQuery} from '@/shared/middleware/graphql';
import {useCallback, useMemo, useState} from 'react';
import {useNavigate} from 'react-router-dom';

import getAutomationAiTrackStepStatuses from '../getAutomationAiTrackStepStatuses';

const AI_HUB_HREF = '/automation/ai-hub';

const AUTOMATION_API_KEY_SOURCE =
    'your own workspace API key created under Settings → API Keys (a Development key is best for building workflows)';

interface AutomationAiTrackProps {
    aiHubAvailable: boolean;
    aiHubUsed: boolean;
    completed: boolean;
    mcpAvailable: boolean;
    mcpUsed: boolean;
}

const AutomationAiTrack = ({aiHubAvailable, aiHubUsed, completed, mcpAvailable, mcpUsed}: AutomationAiTrackProps) => {
    const [stepExpandedOverrides, setStepExpandedOverrides] = useState<Record<string, boolean>>({});

    const navigate = useNavigate();

    const {data: canonicalUrlData} = useManagementMcpServerCanonicalUrlQuery(undefined, {enabled: mcpAvailable});

    const mcpServerUrl = canonicalUrlData?.managementMcpServerCanonicalUrl;

    const stepStatuses = getAutomationAiTrackStepStatuses({aiHubUsed, mcpAvailable, mcpUsed});

    const toggleStep = useCallback((stepId: string, expanded: boolean) => {
        setStepExpandedOverrides((previousOverrides) => ({...previousOverrides, [stepId]: !expanded}));
    }, []);

    const steps = useMemo<JourneyStepI[]>(() => {
        const builtSteps: JourneyStepI[] = [];

        if (mcpAvailable) {
            builtSteps.push({
                action: mcpUsed && <StepDoneText text="Client connected" />,
                content: (
                    <div className="space-y-3">
                        <p className="text-sm text-content-neutral-secondary">
                            The step completes on the first tool call your client makes.
                        </p>

                        {mcpServerUrl && (
                            <McpConnectPanel
                                apiKeySource={AUTOMATION_API_KEY_SOURCE}
                                bytechefSkills
                                mcpServerUrl={mcpServerUrl}
                                sensitive={false}
                            />
                        )}
                    </div>
                ),
                description: 'Manage projects, workflows and deployments from Claude, Cursor or any MCP client.',
                id: 'mcp',
                label: 'Connect an AI client over MCP',
                status: stepStatuses.mcp,
            });
        }

        if (aiHubAvailable) {
            builtSteps.push({
                action: aiHubUsed && <StepDoneText text="AI Hub used" />,
                content: (
                    <Button label="Open AI Hub" onClick={() => navigate(AI_HUB_HREF)} size="sm" variant="outline" />
                ),
                description: 'Ask the AI Hub to create a project and build its workflows for you.',
                id: 'aiHub',
                label: 'Build with the AI Hub',
                status: stepStatuses.aiHub,
            });
        }

        return builtSteps.map((step) => {
            const expanded = stepExpandedOverrides[step.id] ?? (!completed && step.status !== 'complete');

            return {
                ...step,
                content: expanded && step.content,
                expanded,
                onToggle: () => toggleStep(step.id, expanded),
            };
        });
    }, [
        aiHubAvailable,
        aiHubUsed,
        completed,
        mcpAvailable,
        mcpServerUrl,
        mcpUsed,
        navigate,
        stepExpandedOverrides,
        stepStatuses,
        toggleStep,
    ]);

    return (
        <section aria-labelledby="automation-ai-track-title" className="space-y-3">
            <div>
                <h2 className="font-semibold text-content-neutral-primary" id="automation-ai-track-title">
                    Build with AI
                </h2>

                <p className="text-sm text-content-neutral-secondary">
                    Describe what you want and let an agent build it.
                </p>
            </div>

            <JourneySteps aria-label="AI setup steps" orientation="vertical" steps={steps} />
        </section>
    );
};

export default AutomationAiTrack;
