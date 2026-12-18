import {Popover, PopoverAnchor, PopoverContent} from '@/components/ui/popover';
import {type ReactNode} from 'react';

import {type WorkflowStepI} from '../utils/workflowSteps';

interface WorkflowStepDetailsProps {
    id: string;
    onClose: () => void;
    onPointerEnter: () => void;
    /** Called when the mouse leaves; a finger also leaves when it lifts or starts to scroll. */
    onMouseLeave: () => void;
    /** The titles of the steps whose data this one uses. */
    sourceTitles: string[];
    step: WorkflowStepI;
    stepElement: HTMLElement;
}

const Fact = ({children, label}: {children: ReactNode; label: string}) => (
    <div className="grid grid-cols-[5rem_1fr] gap-x-3">
        <dt className="text-content-neutral-secondary">{label}</dt>

        <dd className="min-w-0 break-words text-content-neutral-primary">{children}</dd>
    </div>
);

/** Tells about one step what does not fit on its card. */
const WorkflowStepDetails = ({
    id,
    onClose,
    onMouseLeave,
    onPointerEnter,
    sourceTitles,
    step,
    stepElement,
}: WorkflowStepDetailsProps) => {
    const {apps, description, disabled, subtitle, summary, title} = step;

    const hasFacts = !!summary || sourceTitles.length > 0 || apps.length > 0;

    return (
        <Popover onOpenChange={(open) => !open && onClose()} open>
            <PopoverAnchor virtualRef={{current: stepElement}} />

            <PopoverContent
                className="flex max-h-(--radix-popover-content-available-height) w-80 flex-col gap-2.5 overflow-y-auto p-3.5 text-sm"
                collisionPadding={12}
                id={id}
                onCloseAutoFocus={(event) => event.preventDefault()}
                onInteractOutside={(event) => {
                    // The step itself decides what a tap on it does.
                    if (stepElement.contains(event.target as Node)) {
                        event.preventDefault();
                    }
                }}
                onOpenAutoFocus={(event) => event.preventDefault()}
                onPointerEnter={onPointerEnter}
                onPointerLeave={({pointerType}) => pointerType === 'mouse' && onMouseLeave()}
                role="tooltip"
                side="right"
                sideOffset={8}
            >
                <div>
                    <p className="font-semibold break-words text-content-neutral-primary">{title}</p>

                    {(disabled || subtitle !== title) && (
                        <p className="text-xs text-content-neutral-secondary">
                            {disabled ? `Disabled · ${subtitle}` : subtitle}
                        </p>
                    )}
                </div>

                {description.length > 0 && (
                    <p className="break-words whitespace-pre-line text-content-neutral-primary">
                        {description.map(({reference, text}, partIndex) =>
                            reference ? (
                                <span
                                    className="rounded-sm bg-surface-neutral-secondary px-1 font-medium"
                                    key={partIndex}
                                >
                                    {text}
                                </span>
                            ) : (
                                text
                            )
                        )}
                    </p>
                )}

                {hasFacts && (
                    <dl className="flex flex-col gap-1.5 border-t border-stroke-neutral-secondary pt-2.5 text-xs">
                        {summary && <Fact label={summary.label}>{summary.text}</Fact>}

                        {sourceTitles.length > 0 && <Fact label="Data from">{sourceTitles.join(', ')}</Fact>}

                        {apps.length > 0 && (
                            <Fact label="Uses">
                                {apps.map(({componentName, label}) => (
                                    <span className="block" key={componentName}>
                                        {label}
                                    </span>
                                ))}
                            </Fact>
                        )}
                    </dl>
                )}
            </PopoverContent>
        </Popover>
    );
};

export default WorkflowStepDetails;
