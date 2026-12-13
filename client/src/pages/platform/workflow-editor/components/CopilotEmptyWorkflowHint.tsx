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
    const {available, dismissed, setDismissed} = useCopilotEmptyWorkflowHintStore(
        useShallow((state) => ({
            available: state.available,
            dismissed: state.dismissed,
            setDismissed: state.setDismissed,
        }))
    );
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const openCopilot = useOpenCopilot();

    if (!available || dismissed || !copilotEnabled) {
        return null;
    }

    return (
        <div
            className="nodrag nopan absolute top-full left-1/2 mt-8 w-max -translate-x-1/2 cursor-default rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary p-3 text-left shadow-sm"
            onClick={stopPropagation}
            onContextMenu={stopPropagation}
            onDoubleClick={stopPropagation}
            onKeyDown={stopPropagation}
            role="note"
        >
            <div className="flex items-start gap-2">
                <SparklesIcon aria-hidden="true" className="mt-0.5 size-4 shrink-0 text-content-brand-primary" />

                <p className="flex-1 text-xs text-content-neutral-secondary">
                    Describe the flow and the Copilot builds it for you.
                </p>

                <button
                    aria-label="Close the Copilot hint"
                    className="text-content-neutral-secondary hover:text-content-neutral-primary"
                    onClick={() => setDismissed(true)}
                    type="button"
                >
                    <XIcon className="size-3.5" />
                </button>
            </div>

            <Button
                className="mt-2 w-full"
                label="Build with Copilot"
                onClick={() =>
                    openCopilot({
                        composerPlaceholder: COMPOSER_PLACEHOLDER,
                        mode: MODE.BUILD,
                        source: Source.WORKFLOW_EDITOR,
                    })
                }
                size="sm"
                variant="outline"
            />
        </div>
    );
};

export default CopilotEmptyWorkflowHint;
