import Button from '@/components/Button/Button';
import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {SparklesIcon, XIcon} from 'lucide-react';
import {toast} from 'sonner';
import {useShallow} from 'zustand/react/shallow';

const AiHubFirstPageMessage = () => {
    const {firstPage, firstPageMessageDismissed, setFirstPage, setFirstPageMessageDismissed} = useAiHubSettingsStore(
        useShallow((state) => ({
            firstPage: state.firstPage,
            firstPageMessageDismissed: state.firstPageMessageDismissed,
            setFirstPage: state.setFirstPage,
            setFirstPageMessageDismissed: state.setFirstPageMessageDismissed,
        }))
    );
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    if (firstPage || firstPageMessageDismissed) {
        return null;
    }

    const replacedPage = currentEnvironmentId === DEVELOPMENT_ENVIRONMENT ? 'Projects' : 'Deployments';

    const handleAcceptClick = () => {
        setFirstPage(true);

        toast.success('The AI Hub is now your first page.', {
            action: {
                label: 'Undo',
                onClick: () => setFirstPage(false),
            },
            description: 'You can change this in Your account → Appearance.',
        });
    };

    const handleDismissClick = () => {
        setFirstPageMessageDismissed(true);

        toast.info('You can set this later in Your account → Appearance.');
    };

    return (
        <section
            aria-label="First page"
            className="mx-auto flex w-full max-w-2xl flex-wrap items-center gap-3 rounded-lg border border-stroke-brand-primary/40 bg-surface-neutral-primary p-3"
        >
            <SparklesIcon aria-hidden="true" className="size-5 shrink-0 text-content-brand-primary" />

            <div className="flex min-w-48 flex-1 flex-col">
                <span className="text-sm font-semibold">Start here every time?</span>

                <span className="text-xs text-muted-foreground">
                    {`Open the AI Hub first instead of ${replacedPage}.`}
                </span>
            </div>

            <div className="flex items-center gap-1">
                <Button label="Make it my first page" onClick={handleAcceptClick} size="sm" variant="outline" />

                <Button
                    aria-label="Dismiss"
                    className="text-muted-foreground"
                    icon={<XIcon />}
                    onClick={handleDismissClick}
                    size="iconXs"
                    variant="ghost"
                />
            </div>
        </section>
    );
};

export default AiHubFirstPageMessage;
