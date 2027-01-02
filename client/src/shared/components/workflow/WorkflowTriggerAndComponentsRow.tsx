import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {WorkflowComponentIconDefinitionType} from '@/pages/automation/project/components/projects-sidebar/components/WorkflowComponentsIcon';
import WorkflowComponentsList from '@/shared/components/WorkflowComponentsList';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {ComponentIcon} from 'lucide-react';
import {useMemo} from 'react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

const MANUAL_COMPONENT_NAME = 'manual';

const MANUAL_TRIGGER = {description: '', label: 'Manual', type: 'manual/v1/manual'};

interface WorkflowTriggerSourceI {
    triggers?: Array<{description?: string; label?: string; type?: string}>;
    workflowTriggerComponentNames?: Array<string>;
}

interface TriggerDataI {
    componentName: string;
    description: string;
    iconSrc: string;
    label: string;
}

interface WorkflowTriggerAndComponentsRowProps {
    className?: string;
    filteredComponentNames?: string[];
    fitToWidth?: boolean;
    maxIcons?: number;
    truncateTriggerLabel?: boolean;
    workflow: WorkflowTriggerSourceI;
    workflowComponentDefinitions: Record<string, WorkflowComponentIconDefinitionType | undefined>;
    workflowTaskDispatcherDefinitions: Record<string, WorkflowComponentIconDefinitionType | undefined>;
}

const WorkflowTriggerAndComponentsRow = ({
    className,
    filteredComponentNames,
    fitToWidth,
    maxIcons,
    truncateTriggerLabel,
    workflow,
    workflowComponentDefinitions,
    workflowTaskDispatcherDefinitions,
}: WorkflowTriggerAndComponentsRowProps) => {
    const workflowTriggerComponentNames = workflow.workflowTriggerComponentNames ?? [];

    const runsManually =
        !workflow.triggers?.[0] &&
        (workflowTriggerComponentNames[0] === MANUAL_COMPONENT_NAME ||
            (workflow.triggers?.length === 0 && workflowTriggerComponentNames.length === 0));

    const triggerFromWorkflow = runsManually ? MANUAL_TRIGGER : workflow.triggers?.[0];
    const triggerComponentName = runsManually ? MANUAL_COMPONENT_NAME : workflow.workflowTriggerComponentNames?.[0];
    const triggerType = triggerFromWorkflow?.type;

    const triggerVersionNumber = triggerType ? +triggerType.split('/')[1].replace('v', '') : 1;

    const {data: triggerComponentDefinition} = useGetComponentDefinitionQuery(
        {
            componentName: triggerComponentName || '',
            componentVersion: triggerVersionNumber,
        },
        !!triggerComponentName
    );

    const triggerData = useMemo<TriggerDataI | null>(() => {
        if (!triggerComponentName && !triggerFromWorkflow) {
            return null;
        }

        const triggerDefinition =
            workflowComponentDefinitions[triggerComponentName || ''] ?? triggerComponentDefinition;

        const matchedTrigger = triggerComponentDefinition?.triggers?.find(
            (trigger) => trigger.name === triggerFromWorkflow?.type?.split('/')[2]
        );

        if (!matchedTrigger && !triggerFromWorkflow) {
            return null;
        }

        return {
            componentName: triggerDefinition?.title || triggerComponentName || 'Unknown Trigger',
            description: matchedTrigger?.description || triggerFromWorkflow?.description || '',
            iconSrc: triggerDefinition?.icon || '',
            label: matchedTrigger?.title || triggerFromWorkflow?.label || '',
        };
    }, [triggerComponentDefinition, triggerComponentName, triggerFromWorkflow, workflowComponentDefinitions]);

    const taskOnlyComponentNames = useMemo(() => {
        if (!filteredComponentNames) {
            return [];
        }

        const triggerCount = workflow.workflowTriggerComponentNames?.length ?? 0;

        return filteredComponentNames.slice(triggerCount);
    }, [filteredComponentNames, workflow.workflowTriggerComponentNames]);

    const triggerLabel = triggerData?.label || triggerData?.componentName || '';

    const shrinkTriggerLabel = fitToWidth || truncateTriggerLabel;

    const triggerBadge = (
        <div className={twMerge('flex', shrinkTriggerLabel ? 'min-w-0' : 'shrink-0')}>
            {shrinkTriggerLabel ? (
                <Badge className="max-w-full" styleType="outline-outline" weight="semibold">
                    <span className="truncate">{triggerLabel}</span>
                </Badge>
            ) : (
                <Badge label={triggerLabel} styleType="outline-outline" weight="semibold" />
            )}
        </div>
    );

    return (
        <div className={twMerge('flex items-center gap-1', shrinkTriggerLabel && 'min-w-0', className)}>
            {triggerData && (
                <div className={twMerge('flex items-center gap-1', shrinkTriggerLabel ? 'min-w-0' : 'shrink-0')}>
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <div className="flex shrink-0 items-center justify-center rounded-full border border-stroke-neutral-primary bg-surface-neutral-primary p-1">
                                {triggerData.iconSrc ? (
                                    <InlineSVG
                                        className="size-5"
                                        loader={<ComponentIcon className="size-5 flex-none" />}
                                        src={triggerData.iconSrc}
                                        title={null}
                                    />
                                ) : (
                                    <ComponentIcon className="size-3 flex-none text-content-neutral-primary" />
                                )}
                            </div>
                        </TooltipTrigger>

                        <TooltipContent>{triggerData.componentName}</TooltipContent>
                    </Tooltip>

                    {shrinkTriggerLabel || triggerData.description ? (
                        <Tooltip>
                            <TooltipTrigger asChild>{triggerBadge}</TooltipTrigger>

                            <TooltipContent className="max-w-xs text-sm" side="right">
                                {shrinkTriggerLabel && <div className="font-semibold">{triggerLabel}</div>}

                                {triggerData.description && <div>{triggerData.description}</div>}
                            </TooltipContent>
                        </Tooltip>
                    ) : (
                        triggerBadge
                    )}
                </div>
            )}

            <WorkflowComponentsList
                filteredComponentNames={taskOnlyComponentNames}
                fitToWidth={fitToWidth}
                maxIcons={maxIcons}
                workflowComponentDefinitions={workflowComponentDefinitions}
                workflowTaskDispatcherDefinitions={workflowTaskDispatcherDefinitions}
            />
        </div>
    );
};

export default WorkflowTriggerAndComponentsRow;
