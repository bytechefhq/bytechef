import Button from '@/components/Button/Button';
import StepDoneText from '@/components/GettingStarted/StepDoneText';
import JourneySteps, {JourneyStepI} from '@/components/JourneySteps/JourneySteps';
import AiProvidersDialog from '@/shared/components/ai/AiProvidersDialog';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import {useHasEnabledAiProvider} from '@/shared/hooks/useHasEnabledAiProvider';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {useManagementMcpServerCanonicalUrlQuery} from '@/shared/middleware/graphql';
import {AI_HUB_PATH, type AiHubLocationStateI} from '@/shared/navigation/aiHubNavigation';
import {useCallback, useMemo, useState} from 'react';
import {useNavigate} from 'react-router-dom';

import getAutomationAiTrackStepStatuses from '../getAutomationAiTrackStepStatuses';

export const AI_HUB_STARTER_PROMPT =
    'Create a project called My first automation with a workflow that gets https://api.github.com/repos/bytechefhq/bytechef with an HTTP request and logs the number of stars.';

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
    const [aiProvidersDialogOpen, setAiProvidersDialogOpen] = useState(false);
    const [aiProviderStepShown, setAiProviderStepShown] = useState(false);
    const [stepExpandedOverrides, setStepExpandedOverrides] = useState<Record<string, boolean>>({});

    const navigate = useNavigate();

    const isTenantAdmin = useIsTenantAdmin();

    const {data: canonicalUrlData} = useManagementMcpServerCanonicalUrlQuery(undefined, {enabled: mcpAvailable});

    const {hasEnabledAiProvider, isPending: aiProviderPending} = useHasEnabledAiProvider();

    const mcpServerUrl = canonicalUrlData?.managementMcpServerCanonicalUrl;

    const aiProviderReady = aiProviderPending || hasEnabledAiProvider;

    if (aiHubAvailable && !aiProviderReady && !aiProviderStepShown) {
        setAiProviderStepShown(true);
    }

    const showAiProviderStep = aiHubAvailable && aiProviderStepShown;

    const stepStatuses = getAutomationAiTrackStepStatuses({aiHubUsed, aiProviderReady, mcpAvailable, mcpUsed});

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

        if (showAiProviderStep) {
            builtSteps.push({
                action: aiProviderReady && <StepDoneText text="AI provider ready" />,
                content: isTenantAdmin ? (
                    <Button
                        label="Set up AI providers"
                        onClick={() => setAiProvidersDialogOpen(true)}
                        size="sm"
                        variant={aiProviderReady ? 'outline' : 'default'}
                    />
                ) : (
                    <p className="text-sm text-content-neutral-secondary">
                        Ask an administrator to set up an AI provider.
                    </p>
                ),
                description:
                    'The AI Hub needs a chat model. Add an Anthropic, OpenAI or other provider key, or run a local model with Ollama.',
                id: 'aiProvider',
                label: 'Set up an AI provider',
                status: stepStatuses.aiProvider,
            });
        }

        if (aiHubAvailable) {
            const aiHubLocationState: AiHubLocationStateI = {aiHubPrompt: AI_HUB_STARTER_PROMPT};

            builtSteps.push({
                action: aiHubUsed && <StepDoneText text="AI Hub used" />,
                content: aiProviderReady ? (
                    <div className="space-y-3">
                        <div className="space-y-1 rounded-lg bg-muted/50 p-4">
                            <p className="text-sm font-medium text-muted-foreground">Try this prompt</p>

                            <p className="text-sm text-foreground">{AI_HUB_STARTER_PROMPT}</p>
                        </div>

                        <div className="flex flex-wrap gap-2">
                            <Button
                                label="Try it in AI Hub"
                                onClick={() => navigate(AI_HUB_PATH, {state: aiHubLocationState})}
                                size="sm"
                            />

                            <Button
                                label="Open AI Hub"
                                onClick={() => navigate(AI_HUB_PATH)}
                                size="sm"
                                variant="outline"
                            />
                        </div>
                    </div>
                ) : (
                    <p className="text-sm text-content-neutral-secondary">Set up an AI provider first.</p>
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
        aiProviderReady,
        completed,
        isTenantAdmin,
        mcpAvailable,
        mcpServerUrl,
        mcpUsed,
        navigate,
        showAiProviderStep,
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

            <AiProvidersDialog onOpenChange={setAiProvidersDialogOpen} open={aiProvidersDialogOpen} />
        </section>
    );
};

export default AutomationAiTrack;
