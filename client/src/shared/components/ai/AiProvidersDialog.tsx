import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogClose,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import PageLoader from '@/components/PageLoader';
import AiProviderList from '@/pages/settings/platform/ai-providers/components/AiProviderList';
import {useAiDefaultModelQuery} from '@/shared/middleware/graphql';
import {useGetAiProvidersQuery} from '@/shared/queries/platform/aiProviders.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo} from 'react';

interface AiProvidersDialogProps {
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const AiProvidersDialogContent = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {
        data: aiProviders,
        error: aiProvidersError,
        isLoading: aiProvidersLoading,
    } = useGetAiProvidersQuery(currentEnvironmentId);

    const {data: defaultModelData, isPending: defaultModelPending} = useAiDefaultModelQuery({
        environment: String(currentEnvironmentId),
    });

    const defaultModel = defaultModelData?.aiDefaultModel?.model;

    const localProviderWithoutChatModel = useMemo(() => {
        if (defaultModelPending || defaultModel) {
            return undefined;
        }

        return aiProviders?.find(
            (aiProvider) => aiProvider.enabled && aiProvider.supportsText && aiProvider.requiresApiKey === false
        );
    }, [aiProviders, defaultModel, defaultModelPending]);

    return (
        <DialogMain>
            <DialogHeader
                description="Add an API key for Anthropic, OpenAI or another provider, or turn on Ollama to run a model on your own machine. You can pick the model in the AI Hub."
                title="AI Providers"
            />

            <DialogBody className="max-h-[60vh] overflow-y-auto">
                {defaultModel && (
                    <p className="mb-3 text-sm text-content-success-primary">
                        {`The AI Hub is ready. It uses ${defaultModel} unless you pick another model.`}
                    </p>
                )}

                {localProviderWithoutChatModel && (
                    <p className="mb-3 text-sm text-content-warning-primary">
                        {`${localProviderWithoutChatModel.name} is turned on but has no chat model. Download one, for example with ollama pull qwen3:8b, or add a key for another provider.`}
                    </p>
                )}

                <PageLoader errors={[aiProvidersError]} loading={aiProvidersLoading}>
                    {aiProviders && <AiProviderList aiProviders={aiProviders} environment={currentEnvironmentId} />}
                </PageLoader>
            </DialogBody>

            <DialogFooter>
                <DialogClose asChild>
                    <Button label="Done" type="button" />
                </DialogClose>
            </DialogFooter>
        </DialogMain>
    );
};

const AiProvidersDialog = ({onOpenChange, open}: AiProvidersDialogProps) => (
    <Dialog onOpenChange={onOpenChange} open={open}>
        <DialogContent size="lg">{open && <AiProvidersDialogContent />}</DialogContent>
    </Dialog>
);

export default AiProvidersDialog;
