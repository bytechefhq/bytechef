import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import UnsavedChangesAlertDialog from '@/components/UnsavedChangesAlertDialog';
import AiHubAiAgentViewer from '@/ee/pages/automation/ai-hub/AiHubAiAgentViewer';
import AiHubDataTableViewer from '@/ee/pages/automation/ai-hub/AiHubDataTableViewer';
import AiHubWorkflowViewer from '@/ee/pages/automation/ai-hub/AiHubWorkflowViewer';
import WorkflowTabLabel from '@/ee/pages/automation/ai-hub/WorkflowTabLabel';
import ResourcePickerMenu from '@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu';
import openPickedResource from '@/ee/pages/automation/ai-hub/resource-picker/openPickedResource';
import AiHubResourceViewer from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewer';
import {AI_HUB_RESOURCES, isResourceTab} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {
    AiHubResourceTabKindType,
    AiHubTabType,
    aiHubTabsStore,
    getTabDraftKey,
    useAiHubTabsStore,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import CustomComponentDetail from '@/ee/pages/settings/platform/custom-components/CustomComponentDetail';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ProjectCodeWorkflowDetail from '@/pages/platform/code-workflow/ProjectCodeWorkflowDetail';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useSourceDraftStore} from '@/shared/stores/useSourceDraftStore';
import {BlocksIcon, BotIcon, CodeIcon, PanelRightIcon, PlusIcon, TableIcon, XIcon} from 'lucide-react';
import {ReactNode, useEffect, useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const TAB_ICONS: Record<Exclude<AiHubTabType['kind'], AiHubResourceTabKindType | 'workflow'>, ReactNode> = {
    aiAgent: <BotIcon className="size-3.5 shrink-0" />,
    codeWorkflow: <CodeIcon className="size-3.5 shrink-0" />,
    customComponent: <BlocksIcon className="size-3.5 shrink-0" />,
    dataTable: <TableIcon className="size-3.5 shrink-0" />,
};

const EDITOR_TAB_KINDS: AiHubTabType['kind'][] = ['codeWorkflow', 'customComponent', 'file'];

const isEditorTab = (tab: AiHubTabType) => EDITOR_TAB_KINDS.includes(tab.kind);

const AiHubResourcePanelTabIcon = ({tab}: {tab: Exclude<AiHubTabType, {kind: 'workflow'}>}) => {
    if (isResourceTab(tab)) {
        const ResourceIcon = AI_HUB_RESOURCES[tab.kind].icon;

        return <ResourceIcon className="size-3.5 shrink-0" />;
    }

    return TAB_ICONS[tab.kind];
};

const AiHubResourcePanelTabContent = ({tab}: {tab: AiHubTabType}) => {
    switch (tab.kind) {
        case 'aiAgent':
            return <AiHubAiAgentViewer aiAgentId={tab.aiAgentId} key={tab.aiAgentId} name={tab.name} />;
        case 'codeWorkflow':
            return (
                <ProjectCodeWorkflowDetail
                    keepUnsavedDraft
                    key={tab.projectId}
                    language={tab.language}
                    projectId={tab.projectId}
                />
            );
        case 'customComponent':
            return (
                <CustomComponentDetail
                    customComponentId={tab.customComponentId}
                    keepUnsavedDraft
                    key={tab.id}
                    onCustomComponentIdChange={(customComponentId) =>
                        aiHubTabsStore.getState().updateCustomComponentTabId(tab.id, customComponentId)
                    }
                />
            );
        case 'dataTable':
            return (
                <AiHubDataTableViewer
                    dataTableId={tab.dataTableId}
                    environmentId={tab.environmentId}
                    key={tab.dataTableId}
                />
            );
        case 'workflow':
            return <AiHubWorkflowViewer projectId={tab.projectId} projectWorkflowId={tab.projectWorkflowId} />;
        default:
            return <AiHubResourceViewer key={tab.id} tab={tab} />;
    }
};

const isKeptMountedTab = (tab: AiHubTabType) => isResourceTab(tab) && !!AI_HUB_RESOURCES[tab.kind].keepMounted;

const AiHubKeptMountedTab = ({active, tab}: {active: boolean; tab: AiHubTabType}) => {
    const [shown, setShown] = useState(active);

    if (active && !shown) {
        setShown(true);
    }

    if (!shown) {
        return null;
    }

    return (
        <div className={twMerge('min-h-0 flex-1', !active && 'hidden')}>
            <AiHubResourcePanelTabContent tab={tab} />
        </div>
    );
};

const AiHubResourcePanel = () => {
    const [unsavedTabIdToClose, setUnsavedTabIdToClose] = useState<string>();

    const activeTabRef = useRef<HTMLDivElement | null>(null);

    const {activeTabId, closeTab, openTabs, setActiveTab, setRightPanelOpen} = useAiHubTabsStore(
        useShallow((state) => ({
            activeTabId: state.activeTabId,
            closeTab: state.closeTab,
            openTabs: state.openTabs,
            setActiveTab: state.setActiveTab,
            setRightPanelOpen: state.setRightPanelOpen,
        }))
    );

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const activeTab = openTabs.find((tab) => tab.id === activeTabId);
    const unsavedTabToClose = openTabs.find((tab) => tab.id === unsavedTabIdToClose);
    const editorTabs = openTabs.filter(isEditorTab);
    const keptMountedTabs = openTabs.filter(isKeptMountedTab);

    const handleTabClose = (tab: AiHubTabType) => {
        const draftKey = getTabDraftKey(tab);

        if (draftKey !== undefined && draftKey in useSourceDraftStore.getState().drafts) {
            setUnsavedTabIdToClose(tab.id);

            return;
        }

        closeTab(tab.id);
    };

    const handleUnsavedTabDiscard = () => {
        if (unsavedTabToClose) {
            const draftKey = getTabDraftKey(unsavedTabToClose);

            if (draftKey !== undefined) {
                useSourceDraftStore.getState().clearDraft(draftKey);
            }

            closeTab(unsavedTabToClose.id);
        }

        setUnsavedTabIdToClose(undefined);
    };

    useEffect(() => {
        activeTabRef.current?.scrollIntoView({block: 'nearest', inline: 'nearest'});
    }, [activeTabId]);

    return (
        <div className="size-full bg-surface-main py-2 pr-2">
            <div className="flex size-full flex-col overflow-hidden rounded-xl border bg-surface-neutral-primary shadow-sm">
                <div className="flex min-h-12 items-center gap-1 border-b">
                    <div className="flex min-w-0 items-stretch gap-0 overflow-x-auto">
                        {openTabs.map((tab) => {
                            const isActive = tab.id === activeTabId;

                            return (
                                <div
                                    className={twMerge(
                                        'flex items-center gap-1 border-b-2 border-transparent px-4 py-3 text-sm font-medium whitespace-nowrap text-content-neutral-secondary transition-colors',
                                        'hover:border-stroke-brand-primary hover:text-content-brand-primary',
                                        isActive && 'border-stroke-brand-primary text-content-brand-primary'
                                    )}
                                    key={tab.id}
                                    ref={isActive ? activeTabRef : undefined}
                                >
                                    {tab.kind === 'workflow' ? (
                                        <WorkflowTabLabel
                                            name={tab.name}
                                            onClick={() => setActiveTab(tab.id)}
                                            projectId={tab.projectId}
                                        />
                                    ) : (
                                        <button
                                            className="flex max-w-40 items-center gap-1"
                                            onClick={() => setActiveTab(tab.id)}
                                            type="button"
                                        >
                                            <AiHubResourcePanelTabIcon tab={tab} />

                                            <span className="truncate">{tab.name}</span>
                                        </button>
                                    )}

                                    <button
                                        aria-label={`Close ${tab.name}`}
                                        className="ml-1 rounded p-0.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                                        onClick={() => handleTabClose(tab)}
                                        type="button"
                                    >
                                        <XIcon className="size-3" />
                                    </button>
                                </div>
                            );
                        })}
                    </div>

                    <Tooltip>
                        <ResourcePickerMenu
                            onSelect={openPickedResource}
                            trigger={
                                <TooltipTrigger asChild>
                                    <Button
                                        aria-label="Open a resource"
                                        className="ml-1 shrink-0"
                                        icon={<PlusIcon />}
                                        size="icon"
                                        variant="ghost"
                                    />
                                </TooltipTrigger>
                            }
                            workspaceId={currentWorkspaceId ?? 0}
                        />

                        <TooltipContent>Open a resource</TooltipContent>
                    </Tooltip>

                    <div className="ml-auto flex shrink-0 items-center gap-1 px-2">
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    aria-label="Close resource panel"
                                    icon={<PanelRightIcon />}
                                    onClick={() => setRightPanelOpen(false)}
                                    size="icon"
                                    variant="ghost"
                                />
                            </TooltipTrigger>

                            <TooltipContent>Hide resources</TooltipContent>
                        </Tooltip>
                    </div>
                </div>

                {editorTabs.map((tab) => (
                    <div className={twMerge('min-h-0 flex-1', tab.id !== activeTabId && 'hidden')} key={tab.id}>
                        <AiHubResourcePanelTabContent tab={tab} />
                    </div>
                ))}

                {keptMountedTabs.map((tab) => (
                    <AiHubKeptMountedTab
                        active={tab.id === activeTabId}
                        key={`${currentWorkspaceId}:${currentEnvironmentId}:${tab.id}`}
                        tab={tab}
                    />
                ))}

                {activeTab && !isEditorTab(activeTab) && !isKeptMountedTab(activeTab) && (
                    <div className="min-h-0 flex-1">
                        <AiHubResourcePanelTabContent tab={activeTab} />
                    </div>
                )}

                <UnsavedChangesAlertDialog
                    onCancel={() => setUnsavedTabIdToClose(undefined)}
                    onClose={handleUnsavedTabDiscard}
                    open={unsavedTabToClose !== undefined}
                    title={unsavedTabToClose?.kind === 'file' ? 'Discard file changes?' : undefined}
                />

                {!activeTab && (
                    <div className="flex flex-1 items-center justify-center px-4 text-center text-sm text-muted-foreground">
                        Workflows, AI Agents, data tables, deployments, executions, files and other resources you or
                        Basil open appear here.
                    </div>
                )}
            </div>
        </div>
    );
};

export default AiHubResourcePanel;
