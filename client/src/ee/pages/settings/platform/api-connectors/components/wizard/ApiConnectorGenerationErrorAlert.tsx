import Button from '@/components/Button/Button';
import {Alert, AlertDescription, AlertTitle} from '@/components/ui/alert';
import {useApiConnectorWizardStore} from '@/ee/pages/settings/platform/api-connectors/stores/useApiConnectorWizardStore';
import useOpenCopilot from '@/shared/components/copilot/hooks/useOpenCopilot';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {SparklesIcon, TriangleAlertIcon} from 'lucide-react';
import {useShallow} from 'zustand/react/shallow';

const ApiConnectorGenerationErrorAlert = () => {
    const {error, failedJobId} = useApiConnectorWizardStore(
        useShallow((state) => ({error: state.error, failedJobId: state.failedJobId}))
    );
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const openCopilot = useOpenCopilot();

    if (!error) {
        return null;
    }

    const handleAskCopilotClick = () => {
        openCopilot({
            parameters: {generationJobId: failedJobId!},
            source: Source.API_CONNECTOR,
        });
    };

    return (
        <Alert variant="destructive">
            <TriangleAlertIcon />

            <AlertTitle>Generation failed</AlertTitle>

            <AlertDescription>
                <p className="break-words">{error}</p>

                {copilotEnabled && failedJobId && (
                    <Button
                        icon={<SparklesIcon />}
                        label="Ask Copilot"
                        onClick={handleAskCopilotClick}
                        size="sm"
                        variant="outline"
                    />
                )}
            </AlertDescription>
        </Alert>
    );
};

export default ApiConnectorGenerationErrorAlert;
