import Button from '@/components/Button/Button';
import LoadingIcon from '@/components/LoadingIcon';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Tooltip, TooltipContent, TooltipPortal, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import {ScrollArea} from '@/components/ui/scroll-area';
import {Skeleton} from '@/components/ui/skeleton';
import CurrentOperationSelect from '@/pages/platform/workflow-editor/components/CurrentOperationSelect';
import McpToolPermissionsTab from '@/pages/platform/workflow-editor/components/McpToolPermissionsTab';
import DescriptionTab from '@/pages/platform/workflow-editor/components/node-details-tabs/DescriptionTab';
import ConnectionTab from '@/pages/platform/workflow-editor/components/node-details-tabs/connection-tab/ConnectionTab';
import OutputTab from '@/pages/platform/workflow-editor/components/node-details-tabs/output-tab/OutputTab';
import Properties from '@/pages/platform/workflow-editor/components/properties/Properties';
import GraphTransitionsPanel from '@/pages/platform/workflow-editor/components/properties/graph/GraphTransitionsPanel';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import DeprecatedBadge from '@/shared/components/DeprecatedBadge';
import useCopilotLayoutShifted from '@/shared/components/copilot/hooks/useCopilotLayoutShifted';
import {isMcpServerTools} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {
    ActionDefinition,
    ComponentDefinitionBasic,
    WorkflowNodeOutput,
} from '@/shared/middleware/platform/configuration';
import {TabNameType, UpdateWorkflowMutationType} from '@/shared/types';
import {CANVAS_KEYS_BLOCKED_ATTRIBUTE} from '@/shared/util/keyboardFocusGuards';
import {ExternalLinkIcon, InfoIcon, TriangleAlertIcon, XIcon} from 'lucide-react';
import {ReactNode, useMemo, useState} from 'react';
import InlineSVG from 'react-inlinesvg';
import {Link} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import {getClusterElementsLabel} from '../../cluster-element-editor/utils/clusterElementsUtils';
import getAvailableComponentVersions from '../utils/getAvailableComponentVersions';
import getNodeOperationDescription from '../utils/getNodeOperationDescription';
import {resolveMainClusterRootName} from '../utils/resolveClusterRootId';
import {DescriptionTabSkeleton, FieldsetSkeleton, PropertiesTabSkeleton} from './WorkflowEditorSkeletons';
import WorkflowNodeDetailsPanelMissingDefinition from './WorkflowNodeDetailsPanelMissingDefinition';
import {
    WorkflowNodeDetailsErrorI,
    getWorkflowNodeDetailsErrorsSummary,
} from './hooks/getMissingRequiredConnectionErrors';
import getMissingRequiredPropertyLabels from './hooks/getMissingRequiredPropertyLabels';
import useWorkflowNodeDetailsPanel from './hooks/useWorkflowNodeDetailsPanel';

const ERROR_KIND_LABELS: Record<Exclude<WorkflowNodeDetailsErrorI['kind'], 'ISSUE'>, string> = {
    CONNECTION: 'Missing required connection:',
    PROPERTY: 'Missing required property:',
};

function getErrorTabName(error: WorkflowNodeDetailsErrorI): TabNameType | undefined {
    if (error.kind === 'CONNECTION') {
        return 'connection';
    }

    if (error.kind === 'PROPERTY' || error.propertyLabel) {
        return 'properties';
    }

    return undefined;
}

interface WorkflowNodeDetailsPanelProps {
    className?: string;
    closeButton?: ReactNode;
    onClose?: () => void;
    panelOpen?: boolean;
    previousComponentDefinitions: Array<ComponentDefinitionBasic>;
    updateWorkflowMutation: UpdateWorkflowMutationType;
    workflowNodeOutputs: WorkflowNodeOutput[];
}

const WorkflowNodeDetailsPanel = ({
    className,
    closeButton,
    onClose,
    panelOpen,
    previousComponentDefinitions,
    updateWorkflowMutation,
    workflowNodeOutputs,
}: WorkflowNodeDetailsPanelProps) => {
    const [errorsPopoverOpen, setErrorsPopoverOpen] = useState(false);

    const copilotLayoutShifted = useCopilotLayoutShifted();
    const {
        activeDisplayConditionsQuery,
        activeTab,
        awaitingFirstSave,
        componentDefinitionVersions,
        currentActionDefinition,
        currentComponentDefinition,
        currentNode,
        currentOperationName,
        currentOperationProperties,
        currentTaskDispatcherDefinition,
        currentTriggerDefinition,
        currentWorkflowNode,
        currentWorkflowNodeConnections,
        currentWorkflowNodeOperations,
        errors,
        errorsLoading,
        filteredClusterElementOperations,
        getNodeVersion,
        handleOperationSelectChange,
        handlePanelClose,
        handleVersionSelectChange,
        missingDefinitionMessage,
        nodeDefinition,
        nodeTabs,
        operationDataMissing,
        outputDefined,
        outputFileEntry,
        outputFunctionDefined,
        propertiesLoading,
        rootClusterElementNodeData,
        setActiveTab,
        tabDataExists,
        workflow,
        workflowNodeDetailsPanelOpen,
        workflowTestConfigurationConnections,
    } = useWorkflowNodeDetailsPanel({
        previousComponentDefinitions,
        updateWorkflowMutation,
        workflowNodeOutputs,
    });

    const panelOpenedFromIssuesSidebar = useWorkflowNodeDetailsPanelStore(
        (state) => state.panelOpenedFromIssuesSidebar
    );

    const readOnly = useWorkflowEditorReadOnly();

    const nodeVersion = getNodeVersion(currentWorkflowNode);

    const missingDefinitionOperations = useMemo(
        () =>
            missingDefinitionMessage
                ? currentNode?.trigger
                    ? currentComponentDefinition?.triggers
                    : currentComponentDefinition?.actions
                : undefined,
        [currentComponentDefinition, currentNode?.trigger, missingDefinitionMessage]
    );

    const availableVersions = useMemo(
        () => getAvailableComponentVersions({componentDefinitionVersions, nodeVersion}),
        [componentDefinitionVersions, nodeVersion]
    );

    const {heading: errorsHeading, warningOnly: errorsWarningOnly} = useMemo(
        () => getWorkflowNodeDetailsErrorsSummary(errors),
        [errors]
    );

    const errorsSections = useMemo(() => {
        const errorIssues = errors.filter((error) => error.severity !== 'WARNING');
        const warningIssues = errors.filter((error) => error.severity === 'WARNING');

        return [
            {heading: `Errors (${errorIssues.length})`, issues: errorIssues, warning: false},
            {heading: `Warnings (${warningIssues.length})`, issues: warningIssues, warning: true},
        ].filter((section) => section.issues.length > 0);
    }, [errors]);

    const missingRequiredProperties = useMemo(
        () => getMissingRequiredPropertyLabels(errors, currentOperationProperties),
        [currentOperationProperties, errors]
    );

    const isGraphNode = !!currentNode?.taskDispatcher && currentNode.componentName === 'graph';

    const mcpServerTools =
        !!currentNode?.clusterElementType && isMcpServerTools(currentNode.componentName, currentOperationName);

    const displayedOperationProperties = useMemo(
        () =>
            isGraphNode
                ? currentOperationProperties?.filter((property) => property.name !== 'transitions')
                : currentOperationProperties,
        [currentOperationProperties, isGraphNode]
    );

    if (!(panelOpen ?? workflowNodeDetailsPanelOpen)) {
        return <></>;
    }

    const documentationUrl =
        currentActionDefinition?.help?.learnMoreUrl ?? currentTriggerDefinition?.help?.learnMoreUrl;

    const nodeLabel = currentNode?.label || currentWorkflowNode?.title;

    const actionDeprecated =
        !!currentActionDefinition && 'deprecated' in currentActionDefinition && !!currentActionDefinition.deprecated;

    const deprecatedDefinition = actionDeprecated
        ? currentActionDefinition
        : currentTaskDispatcherDefinition?.deprecated
          ? currentTaskDispatcherDefinition
          : undefined;

    return (
        <div
            className={twMerge(
                'absolute top-[15px] bottom-6 z-10 w-screen max-w-workflow-node-details-panel-width overflow-hidden rounded-md border border-stroke-neutral-secondary bg-background dark:bg-popover',
                copilotLayoutShifted ? 'right-[57px]' : 'right-[69px]',
                !className && !panelOpenedFromIssuesSidebar && 'animate-[slideInFromRight_300ms_ease-out]',
                className
            )}
            {...{[CANVAS_KEYS_BLOCKED_ATTRIBUTE]: ''}}
        >
            <div
                aria-label={`${currentNode?.workflowNodeName} component configuration panel`}
                className="h-full"
                key={`${currentNode?.workflowNodeName}-${currentNode?.operationName}`}
            >
                {currentNode?.workflowNodeName && missingDefinitionMessage && (
                    <WorkflowNodeDetailsPanelMissingDefinition
                        closeButton={closeButton}
                        label={nodeLabel || currentNode.label}
                        message={missingDefinitionMessage}
                        onClose={onClose || handlePanelClose}
                        operationSelect={
                            !!missingDefinitionOperations?.length && (
                                <CurrentOperationSelect
                                    handleValueChange={handleOperationSelectChange}
                                    operations={missingDefinitionOperations}
                                    triggerSelect={currentNode.trigger}
                                    value={currentOperationName}
                                />
                            )
                        }
                        workflowNodeName={currentNode.workflowNodeName}
                    />
                )}

                {currentNode?.workflowNodeName && currentWorkflowNode && !missingDefinitionMessage && (
                    <div className="flex h-full flex-col divide-y divide-muted bg-background dark:bg-popover">
                        <header className="flex h-20 shrink-0 items-center justify-between p-4 text-lg font-medium">
                            <div className="flex min-w-0 flex-1 items-center gap-2">
                                {currentWorkflowNode.icon && (
                                    <InlineSVG
                                        className="size-8 shrink-0"
                                        loader={<LoadingIcon className="mr-2 ml-0 size-6" />}
                                        src={currentWorkflowNode.icon}
                                    />
                                )}

                                <div className="flex min-w-0 flex-1 flex-col items-start">
                                    <div className="flex max-w-full min-w-0 items-center gap-2">
                                        {(nodeLabel?.length ?? 0) > 32 ? (
                                            <Tooltip>
                                                <TooltipTrigger asChild>
                                                    <span className="min-w-0 flex-1 truncate text-lg font-semibold">
                                                        {nodeLabel}
                                                    </span>
                                                </TooltipTrigger>

                                                <TooltipPortal>
                                                    <TooltipContent className="max-w-md break-all" side="bottom">
                                                        {nodeLabel}
                                                    </TooltipContent>
                                                </TooltipPortal>
                                            </Tooltip>
                                        ) : (
                                            <span className="min-w-0 flex-1 truncate text-lg font-semibold">
                                                {nodeLabel}
                                            </span>
                                        )}

                                        {currentWorkflowNode.description && (
                                            <Tooltip>
                                                <TooltipTrigger>
                                                    <InfoIcon className="size-4" />
                                                </TooltipTrigger>

                                                <TooltipPortal>
                                                    <TooltipContent className="max-w-md" side="bottom">
                                                        {currentComponentDefinition
                                                            ? currentComponentDefinition.description
                                                            : currentTaskDispatcherDefinition?.description}
                                                    </TooltipContent>
                                                </TooltipPortal>
                                            </Tooltip>
                                        )}

                                        {deprecatedDefinition && (
                                            <Tooltip>
                                                <TooltipTrigger asChild>
                                                    <span>
                                                        <DeprecatedBadge />
                                                    </span>
                                                </TooltipTrigger>

                                                <TooltipPortal>
                                                    <TooltipContent className="max-w-md" side="bottom">
                                                        {deprecatedDefinition.description}
                                                    </TooltipContent>
                                                </TooltipPortal>
                                            </Tooltip>
                                        )}
                                    </div>

                                    <span className="w-full truncate text-sm text-muted-foreground">
                                        ({currentNode?.workflowNodeName})
                                    </span>
                                </div>
                            </div>

                            {errors.length > 0 && (
                                <Popover onOpenChange={setErrorsPopoverOpen} open={errorsPopoverOpen}>
                                    <PopoverTrigger asChild>
                                        <Button
                                            aria-busy={errorsLoading}
                                            aria-label={errorsHeading}
                                            className={twMerge(
                                                'mr-1 ml-3 h-7 shrink-0 gap-1 rounded-full border px-2 text-xs font-semibold',
                                                errorsWarningOnly
                                                    ? 'border-stroke-warning-primary bg-surface-warning-secondary text-content-warning-primary hover:bg-surface-warning-secondary-hover hover:text-content-warning-primary dark:hover:bg-surface-warning-secondary-hover'
                                                    : 'border-stroke-destructive-primary bg-surface-destructive-secondary text-content-destructive-primary hover:bg-surface-destructive-secondary-hover hover:text-content-destructive-primary dark:hover:bg-surface-destructive-secondary-hover',
                                                errorsLoading && 'opacity-60'
                                            )}
                                            disabled={errorsLoading}
                                            icon={
                                                errorsWarningOnly ? (
                                                    <TriangleAlertIcon aria-hidden="true" className="size-3.5" />
                                                ) : (
                                                    <InfoIcon aria-hidden="true" className="size-3.5" />
                                                )
                                            }
                                            label={String(errors.length)}
                                            variant="ghost"
                                        />
                                    </PopoverTrigger>

                                    <PopoverContent
                                        align="end"
                                        className={twMerge(
                                            'w-[28rem] max-w-[calc(100vw-2rem)] overflow-hidden p-0',
                                            errorsWarningOnly
                                                ? 'border-stroke-warning-secondary'
                                                : 'border-stroke-destructive-secondary'
                                        )}
                                    >
                                        <ScrollArea className="max-h-80">
                                            {errorsSections.map(({heading, issues, warning}) => (
                                                <section aria-label={heading} key={heading}>
                                                    <div className="flex items-center gap-2 px-3 py-2 text-sm font-semibold">
                                                        {warning ? (
                                                            <TriangleAlertIcon
                                                                aria-hidden="true"
                                                                className="size-4 text-content-warning-primary"
                                                            />
                                                        ) : (
                                                            <InfoIcon
                                                                aria-hidden="true"
                                                                className="size-4 text-content-destructive-primary"
                                                            />
                                                        )}

                                                        {heading}
                                                    </div>

                                                    <ul className="flex flex-col gap-2 px-3 pb-3">
                                                        {issues.map((error, index) => {
                                                            const errorTabName = getErrorTabName(error);
                                                            const errorTabAvailable =
                                                                !!errorTabName &&
                                                                nodeTabs.some((tab) => tab.name === errorTabName);

                                                            const errorRowClassName = twMerge(
                                                                'space-x-1 rounded-md border px-3 py-1.5 text-sm',
                                                                warning
                                                                    ? 'border-stroke-warning-secondary bg-surface-warning-secondary'
                                                                    : 'border-stroke-destructive-secondary bg-surface-destructive-secondary'
                                                            );

                                                            const errorContent = (
                                                                <>
                                                                    {error.kind !== 'ISSUE' && (
                                                                        <span className="font-light">
                                                                            {ERROR_KIND_LABELS[error.kind]}
                                                                        </span>
                                                                    )}

                                                                    {error.propertyLabel && (
                                                                        <span className="font-light">
                                                                            {error.propertyLabel}:
                                                                        </span>
                                                                    )}

                                                                    <span>{error.name}</span>
                                                                </>
                                                            );

                                                            return (
                                                                <li key={`${error.kind}_${error.name}_${index}`}>
                                                                    {errorTabAvailable ? (
                                                                        <button
                                                                            className={twMerge(
                                                                                errorRowClassName,
                                                                                'w-full text-left',
                                                                                warning
                                                                                    ? 'hover:bg-surface-warning-secondary-hover'
                                                                                    : 'hover:bg-surface-destructive-secondary-hover'
                                                                            )}
                                                                            onClick={() => {
                                                                                setActiveTab(errorTabName);
                                                                                setErrorsPopoverOpen(false);
                                                                            }}
                                                                            type="button"
                                                                        >
                                                                            {errorContent}
                                                                        </button>
                                                                    ) : (
                                                                        <div className={errorRowClassName}>
                                                                            {errorContent}
                                                                        </div>
                                                                    )}
                                                                </li>
                                                            );
                                                        })}
                                                    </ul>
                                                </section>
                                            ))}
                                        </ScrollArea>
                                    </PopoverContent>
                                </Popover>
                            )}

                            {closeButton ? (
                                closeButton
                            ) : (
                                <Button
                                    aria-label="Close the node details dialog"
                                    icon={<XIcon aria-hidden="true" />}
                                    onClick={onClose || handlePanelClose}
                                    size="icon"
                                    variant="ghost"
                                />
                            )}
                        </header>

                        <main className="flex h-full flex-col overflow-hidden">
                            {!!currentWorkflowNodeOperations?.length && operationDataMissing && (
                                <FieldsetSkeleton bottomBorder label="Actions" />
                            )}

                            {currentWorkflowNodeOperations && !operationDataMissing && (
                                <fieldset className="m-0 min-w-0 border-0 p-0" disabled={readOnly}>
                                    <CurrentOperationSelect
                                        clusterElementLabel={
                                            currentNode.clusterElementType &&
                                            getClusterElementsLabel(currentNode.clusterElementType)
                                        }
                                        description={getNodeOperationDescription({
                                            actionDescription: currentActionDefinition?.description,
                                            clusterElementOperations: filteredClusterElementOperations,
                                            currentNode,
                                            currentOperationName,
                                            rootClusterElementWorkflowNodeName: resolveMainClusterRootName(
                                                currentNode,
                                                rootClusterElementNodeData
                                            ),
                                            triggerDescription: currentTriggerDefinition?.description,
                                        })}
                                        handleValueChange={handleOperationSelectChange}
                                        operations={
                                            (currentNode?.trigger
                                                ? currentComponentDefinition?.triggers
                                                : !!currentNode?.clusterElementType &&
                                                    currentNode?.workflowNodeName !==
                                                        resolveMainClusterRootName(
                                                            currentNode,
                                                            rootClusterElementNodeData
                                                        )
                                                  ? filteredClusterElementOperations
                                                  : currentComponentDefinition?.actions)!
                                        }
                                        triggerSelect={currentNode?.trigger}
                                        value={currentOperationName}
                                    />
                                </fieldset>
                            )}

                            {tabDataExists && (
                                <div className="flex justify-center">
                                    {nodeTabs.map((tab) => (
                                        <Button
                                            className={twMerge(
                                                'grow justify-center rounded-none border-0 border-b border-border bg-background py-5 text-sm font-medium whitespace-nowrap text-content-neutral-secondary hover:border-stroke-brand-primary hover:text-content-brand-primary focus:border-stroke-brand-primary focus:text-content-brand-primary focus:outline-hidden dark:bg-popover',
                                                activeTab === tab?.name &&
                                                    'border-stroke-brand-primary text-content-brand-primary hover:text-content-brand-primary'
                                            )}
                                            key={tab.name}
                                            label={tab.label}
                                            name={tab.name}
                                            onClick={() => setActiveTab(tab.name)}
                                            variant="ghost"
                                        />
                                    ))}
                                </div>
                            )}

                            {currentNode.componentName !== 'manual' && !tabDataExists && (
                                <div className="flex justify-center space-x-2 border-b border-border p-2">
                                    {Array.from({length: 4}).map((_, index) => (
                                        <Skeleton className="h-6 w-1/4" key={index} />
                                    ))}
                                </div>
                            )}

                            <ScrollArea className="h-full max-w-workflow-node-details-panel-width bg-surface-main dark:bg-popover [&_[data-radix-scroll-area-viewport]>div]:block! [&>div]:relative">
                                <div className="size-full max-w-workflow-node-details-panel-width">
                                    {activeTab !== 'output' && (
                                        <fieldset className="m-0 size-full min-w-0 border-0 p-0" disabled={readOnly}>
                                            {activeTab === 'description' &&
                                                (nodeDefinition ? (
                                                    <DescriptionTab
                                                        key={`${currentNode?.componentName}-${currentNode?.type}_description`}
                                                        nodeDefinition={nodeDefinition}
                                                        updateWorkflowMutation={updateWorkflowMutation}
                                                    />
                                                ) : (
                                                    <DescriptionTabSkeleton />
                                                ))}

                                            {activeTab === 'connection' &&
                                                (currentWorkflowNodeConnections.length > 0 ||
                                                    currentComponentDefinition?.connection !== undefined) &&
                                                currentNode &&
                                                currentComponentDefinition && (
                                                    <ConnectionTab
                                                        componentConnections={currentWorkflowNodeConnections}
                                                        currentComponentDefinition={currentComponentDefinition}
                                                        key={`${currentNode?.workflowNodeName}_connection`}
                                                        updateWorkflowMutation={updateWorkflowMutation}
                                                        workflowId={workflow.id!}
                                                        workflowNodeName={currentNode?.workflowNodeName}
                                                        workflowTestConfigurationConnections={
                                                            workflowTestConfigurationConnections
                                                        }
                                                    />
                                                )}

                                            {activeTab === 'properties' &&
                                                isGraphNode &&
                                                currentNode?.workflowNodeName && (
                                                    <GraphTransitionsPanel graphId={currentNode.workflowNodeName} />
                                                )}

                                            {activeTab === 'properties' && mcpServerTools && !awaitingFirstSave && (
                                                <McpToolPermissionsTab
                                                    connectionId={
                                                        workflowTestConfigurationConnections?.[0]?.connectionId
                                                    }
                                                    key={`${currentNode?.workflowNodeName}_permissions`}
                                                    readOnly={readOnly}
                                                    updateWorkflowMutation={updateWorkflowMutation}
                                                />
                                            )}

                                            {activeTab === 'properties' &&
                                                (!mcpServerTools || awaitingFirstSave) &&
                                                (!operationDataMissing &&
                                                displayedOperationProperties?.length &&
                                                !awaitingFirstSave &&
                                                !propertiesLoading ? (
                                                    <Properties
                                                        customClassName="p-4"
                                                        displayConditionsQuery={activeDisplayConditionsQuery}
                                                        key={`${currentNode?.componentName}-${currentNode?.type}_${currentOperationName}_properties`}
                                                        operationName={currentOperationName}
                                                        properties={displayedOperationProperties}
                                                    />
                                                ) : (
                                                    <PropertiesTabSkeleton />
                                                ))}
                                        </fieldset>
                                    )}

                                    {activeTab === 'output' && (
                                        <OutputTab
                                            clusterElementType={currentNode?.clusterElementType}
                                            connectionMissing={
                                                (currentComponentDefinition?.connectionRequired ?? false) &&
                                                !workflowTestConfigurationConnections?.length
                                            }
                                            currentNode={currentNode}
                                            currentOperationProperties={currentOperationProperties}
                                            key={`${currentNode?.componentName}-${currentNode?.type}_output`}
                                            missingRequiredProperties={missingRequiredProperties}
                                            onMissingRequiredPropertiesClick={() => setActiveTab('properties')}
                                            outputDefined={outputDefined}
                                            outputFileEntry={outputFileEntry}
                                            outputFunctionDefined={outputFunctionDefined}
                                            parentWorkflowNodeName={resolveMainClusterRootName(
                                                currentNode,
                                                rootClusterElementNodeData
                                            )}
                                            resumePerformFunctionDefined={
                                                (currentActionDefinition as ActionDefinition)
                                                    ?.resumePerformFunctionDefined
                                            }
                                            variablePropertiesDefined={
                                                currentTaskDispatcherDefinition?.variablePropertiesDefined
                                            }
                                            workflowId={workflow.id!}
                                        />
                                    )}
                                </div>
                            </ScrollArea>
                        </main>

                        <footer className="z-50 mt-auto flex items-center justify-between bg-background px-4 py-2 dark:bg-popover">
                            <Select disabled={readOnly} onValueChange={handleVersionSelectChange} value={nodeVersion}>
                                <SelectTrigger
                                    aria-label="Component version"
                                    className="w-auto border-none shadow-none"
                                >
                                    <SelectValue placeholder="Choose version..." />
                                </SelectTrigger>

                                <SelectContent>
                                    {availableVersions.map((version) => (
                                        <SelectItem key={version} value={String(version)}>
                                            v{version}
                                        </SelectItem>
                                    ))}
                                </SelectContent>
                            </Select>

                            {documentationUrl && (
                                <Link target="_blank" to={documentationUrl}>
                                    <Button size="sm" variant="ghost">
                                        Documentation <ExternalLinkIcon />
                                    </Button>
                                </Link>
                            )}
                        </footer>
                    </div>
                )}
            </div>
        </div>
    );
};

export default WorkflowNodeDetailsPanel;
