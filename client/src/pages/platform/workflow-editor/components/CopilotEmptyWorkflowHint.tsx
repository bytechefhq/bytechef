import Button from '@/components/Button/Button';
import useOpenCopilot from '@/shared/components/copilot/hooks/useOpenCopilot';
import {MODE, Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {SparklesIcon, XIcon} from 'lucide-react';
import {SyntheticEvent} from 'react';
import {useShallow} from 'zustand/react/shallow';

import {useCopilotEmptyWorkflowHintStore} from '../stores/useCopilotEmptyWorkflowHintStore';

const COMPOSER_PLACEHOLDER = 'Describe the workflow you want to build';

const stopPropagation = (event: SyntheticEvent) => event.stopPropagation();

const CopilotEmptyWorkflowHint = () => {
    const {available, covered, dismissed, setDismissed} = useCopilotEmptyWorkflowHintStore(
        useShallow((state) => ({
            available: state.available,
            covered: state.covered,
            dismissed: state.dismissed,
            setDismissed: state.setDismissed,
        }))
    );
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const openCopilot = useOpenCopilot();

    if (!available || covered || dismissed || !copilotEnabled) {
        return null;
    }

    return (
        <div
            className="nodrag nopan absolute top-full left-1/2 mt-12 flex -translate-x-1/2 cursor-default items-center gap-2 rounded-md border border-stroke-neutral-tertiary bg-surface-main py-1.5 pr-1.5 pl-3 shadow-sm"
            onClick={stopPropagation}
            onContextMenu={stopPropagation}
            onDoubleClick={stopPropagation}
            onKeyDown={stopPropagation}
        >
            <button
                className="flex items-center gap-2 text-xs font-medium whitespace-nowrap text-content-neutral-primary hover:text-content-brand-primary"
                onClick={() =>
                    openCopilot({
                        composerPlaceholder: COMPOSER_PLACEHOLDER,
                        mode: MODE.BUILD,
                        source: Source.WORKFLOW_EDITOR,
                    })
                }
                type="button"
            >
                <SparklesIcon aria-hidden="true" className="size-4 shrink-0 text-content-brand-primary" />
                Describe your workflow and Copilot will build it
            </button>

            <Button
                aria-label="Close the Copilot hint"
                icon={<XIcon className="size-auto" />}
                onClick={() => setDismissed(true)}
                size="iconXs"
                title="Dismiss"
                variant="destructiveGhost"
            />
        </div>
    );
};

export default CopilotEmptyWorkflowHint;
