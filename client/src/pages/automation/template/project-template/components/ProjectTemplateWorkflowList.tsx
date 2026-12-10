import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {PlayIcon} from 'lucide-react';
import {KeyboardEvent, useRef} from 'react';
import {twMerge} from 'tailwind-merge';

export interface TemplateWorkflowAppI {
    icon?: string | null;
    name: string;
    title: string;
}

export interface TemplateWorkflowItemI {
    apps: TemplateWorkflowAppI[];
    description?: string | null;
    id: string;
    label: string;
    stepCount: number;
    triggerIcon?: string | null;
    triggerTitle: string;
}

interface ProjectTemplateWorkflowListProps {
    labelledBy: string;
    onSelect: (workflowId: string) => void;
    panelId: string;
    selectedWorkflowId?: string;
    workflows: TemplateWorkflowItemI[];
}

export const getWorkflowTabId = (workflowId: string) => `template-workflow-tab-${workflowId}`;

const ProjectTemplateWorkflowList = ({
    labelledBy,
    onSelect,
    panelId,
    selectedWorkflowId,
    workflows,
}: ProjectTemplateWorkflowListProps) => {
    const tabButtonsRef = useRef<Array<HTMLButtonElement | null>>([]);

    const handleKeyDown = (event: KeyboardEvent<HTMLButtonElement>, index: number) => {
        const lastIndex = workflows.length - 1;

        let nextIndex: number | undefined;

        if (event.key === 'ArrowDown') {
            nextIndex = index === lastIndex ? 0 : index + 1;
        } else if (event.key === 'ArrowUp') {
            nextIndex = index === 0 ? lastIndex : index - 1;
        } else if (event.key === 'Home') {
            nextIndex = 0;
        } else if (event.key === 'End') {
            nextIndex = lastIndex;
        }

        if (nextIndex === undefined) {
            return;
        }

        event.preventDefault();

        // Manual activation: arrows only move focus, Enter or Space (the button's click) opens the workflow, so
        // scrolling through the list does not rebuild the canvas preview on every key press.
        tabButtonsRef.current[nextIndex]?.focus();
    };

    return (
        <div aria-labelledby={labelledBy} aria-orientation="vertical" className="flex flex-col gap-1" role="tablist">
            {workflows.map((workflow, index) => {
                const selected = workflow.id === selectedWorkflowId;
                const tabId = getWorkflowTabId(workflow.id);

                return (
                    <button
                        aria-controls={panelId}
                        aria-describedby={workflow.description ? `${tabId}-description` : undefined}
                        aria-labelledby={`${tabId}-label`}
                        aria-selected={selected}
                        className={twMerge(
                            'flex w-full flex-col gap-1.5 rounded-lg border border-transparent px-3 py-2.5 text-left hover:bg-surface-neutral-primary-hover focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                            selected &&
                                'border-stroke-brand-secondary bg-surface-brand-secondary hover:bg-surface-brand-secondary'
                        )}
                        id={tabId}
                        key={workflow.id}
                        onClick={() => onSelect(workflow.id)}
                        onKeyDown={(event) => handleKeyDown(event, index)}
                        ref={(element) => {
                            tabButtonsRef.current[index] = element;
                        }}
                        role="tab"
                        tabIndex={selected ? 0 : -1}
                        type="button"
                    >
                        <span
                            className={twMerge(
                                'text-sm font-medium text-content-neutral-primary',
                                selected && 'text-content-brand-primary'
                            )}
                            id={`${tabId}-label`}
                        >
                            {workflow.label}
                        </span>

                        {workflow.description && (
                            <span
                                className="line-clamp-2 text-xs text-content-neutral-secondary"
                                id={`${tabId}-description`}
                            >
                                {workflow.description}
                            </span>
                        )}

                        <span className="flex flex-wrap items-center gap-x-2.5 gap-y-1">
                            <span className="inline-flex items-center gap-1 rounded-full bg-surface-neutral-secondary py-px pr-2 pl-1.5 text-xs text-content-neutral-secondary">
                                {workflow.triggerIcon ? (
                                    <LazyLoadSVG className="size-3 shrink-0" src={workflow.triggerIcon} />
                                ) : (
                                    <PlayIcon className="size-3 shrink-0" />
                                )}

                                {workflow.triggerTitle}
                            </span>

                            <span className="flex items-center gap-1.5">
                                {workflow.apps.map((app) => (
                                    <span
                                        aria-label={app.title}
                                        className="inline-flex"
                                        key={app.name}
                                        role="img"
                                        title={app.title}
                                    >
                                        {app.icon && <LazyLoadSVG className="size-3.5" src={app.icon} />}
                                    </span>
                                ))}
                            </span>
                        </span>
                    </button>
                );
            })}
        </div>
    );
};

export default ProjectTemplateWorkflowList;
