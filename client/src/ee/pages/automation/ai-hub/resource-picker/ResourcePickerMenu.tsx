import {Command, CommandGroup, CommandInput, CommandItem, CommandList} from '@/components/ui/command';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import ChatToolsBranch from '@/ee/pages/automation/ai-hub/resource-picker/ChatToolsBranch';
import {AI_HUB_RESOURCES} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import useAiHubAvailableResourceKinds from '@/ee/pages/automation/ai-hub/resources/useAiHubAvailableResourceKinds';
import useAiHubResourcePickerItems, {
    AiHubResourcePickerSectionI,
} from '@/ee/pages/automation/ai-hub/resources/useAiHubResourcePickerItems';
import {AiHubResourceTabKindType} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useAiAgentsQuery} from '@/shared/middleware/graphql';
import {useGetProjectWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {BotIcon, ChevronLeftIcon, ChevronRightIcon, WorkflowIcon, WrenchIcon} from 'lucide-react';
import {ReactNode, useMemo, useState} from 'react';
import {useDebouncedCallback} from 'use-debounce';

export interface AiAgentResourcePickerSelectionI {
    id: string;
    kind: 'aiAgent';
    name: string;
}

export interface WorkflowResourcePickerSelectionI {
    id: string;
    kind: 'workflow';
    name: string;
    projectId: string;
    projectWorkflowId: number;
}

export interface ResourceResourcePickerSelectionI {
    id: string;
    kind: AiHubResourceTabKindType;
    name: string;
}

export type ResourcePickerSelectionType =
    AiAgentResourcePickerSelectionI | ResourceResourcePickerSelectionI | WorkflowResourcePickerSelectionI;

export interface ResourcePickerMenuPropsI {
    workspaceId: number;
    open?: boolean;
    trigger: ReactNode;
    onOpenChange?: (open: boolean) => void;
    onSelect: (selection: ResourcePickerSelectionType) => void;
}

const SECTION_INITIAL_CAP = 20;
const SECTION_EXPAND_INCREMENT = 50;

type MenuPathType = [] | ['aiAgents'] | ['workflows'] | ['workflows', string] | ['tools'] | [AiHubResourceTabKindType];

const EmptyMessage = ({children}: {children: ReactNode}) => (
    <div className="py-6 text-center text-sm text-muted-foreground">{children}</div>
);

interface ResourcePickerResourceSectionProps {
    kind: AiHubResourceTabKindType;
    onSelect: (resource: ResourceResourcePickerSelectionI) => void;
    onShowMore: () => void;
    search: string;
    section: AiHubResourcePickerSectionI;
    showCount: number;
}

const ResourcePickerResourceSection = ({
    kind,
    onSelect,
    onShowMore,
    search,
    section,
    showCount,
}: ResourcePickerResourceSectionProps) => {
    const {icon: ResourceIcon, pluralLabel} = AI_HUB_RESOURCES[kind];

    const items = section.items.filter((item) => item.name.toLowerCase().includes(search));

    let emptyMessage = `No ${pluralLabel}.`;

    if (section.isLoading) {
        emptyMessage = 'Loading…';
    } else if (section.isError) {
        emptyMessage = `Failed to load ${pluralLabel}.`;
    } else if (section.onLoadMore) {
        emptyMessage = `No matching ${pluralLabel} so far.`;
    }

    const handleLoadMore = () => {
        section.onLoadMore?.();

        onShowMore();
    };

    return (
        <CommandGroup heading={pluralLabel}>
            {items.length === 0 && <EmptyMessage>{emptyMessage}</EmptyMessage>}

            {items.slice(0, showCount).map((item) => (
                <CommandItem
                    className="cursor-pointer"
                    key={`${kind}-${item.id}`}
                    onSelect={() => onSelect({id: item.id, kind, name: item.name})}
                    value={`${kind}-${item.id}-${item.name}`}
                >
                    <ResourceIcon className="mr-2 size-3.5" />

                    <span className="truncate">{item.name}</span>
                </CommandItem>
            ))}

            {items.length > showCount && (
                <CommandItem className="cursor-pointer" onSelect={onShowMore} value={`${kind}-show-more`}>
                    <span className="text-xs text-muted-foreground">
                        {`Show ${Math.min(SECTION_EXPAND_INCREMENT, items.length - showCount)} more…`}
                    </span>
                </CommandItem>
            )}

            {items.length <= showCount && section.onLoadMore && (
                <CommandItem
                    className="cursor-pointer"
                    disabled={section.isLoadingMore}
                    onSelect={handleLoadMore}
                    value={`${kind}-load-more`}
                >
                    <span className="text-xs text-muted-foreground">
                        {section.isLoadingMore ? 'Loading…' : `Load older ${pluralLabel}…`}
                    </span>
                </CommandItem>
            )}
        </CommandGroup>
    );
};

const ResourcePickerMenu = ({
    onOpenChange,
    onSelect,
    open: controlledOpen,
    trigger,
    workspaceId,
}: ResourcePickerMenuPropsI) => {
    const [uncontrolledOpen, setUncontrolledOpen] = useState(false);
    const [search, setSearch] = useState('');
    const [debouncedSearch, setDebouncedSearch] = useState('');
    const [menuPath, setMenuPath] = useState<MenuPathType>([]);
    const [aiAgentsShowCount, setAiAgentsShowCount] = useState(SECTION_INITIAL_CAP);
    const [resourceShowCounts, setResourceShowCounts] = useState<Partial<Record<AiHubResourceTabKindType, number>>>({});
    const [workflowsShowCount, setWorkflowsShowCount] = useState(SECTION_INITIAL_CAP);

    const workflowsAvailable = useEnvironmentStore((state) => state.currentEnvironmentId === DEVELOPMENT_ENVIRONMENT);

    const open = controlledOpen ?? uncontrolledOpen;
    const selectedProjectId = menuPath.length === 2 ? menuPath[1] : undefined;

    const {data: projects, isLoading: projectsLoading} = useGetWorkspaceProjectsQuery(
        {id: workspaceId},
        open && workflowsAvailable && isWorkspaceIdKnown(workspaceId)
    );

    const {data: aiAgentsData, isLoading: aiAgentsLoading} = useAiAgentsQuery(
        {workspaceId: String(workspaceId)},
        {enabled: open && isWorkspaceIdKnown(workspaceId)}
    );

    const {data: projectWorkflows, isLoading: projectWorkflowsLoading} = useGetProjectWorkflowsQuery(
        Number(selectedProjectId ?? 0),
        open && selectedProjectId != null
    );

    const availableResourceKinds = useAiHubAvailableResourceKinds();

    const isResourceKindShown = (kind: AiHubResourceTabKindType) =>
        availableResourceKinds.includes(kind) &&
        (menuPath[0] === kind || (menuPath.length === 0 && debouncedSearch !== ''));

    const resourceSections = useAiHubResourcePickerItems(workspaceId, (kind) => open && isResourceKindShown(kind));

    const handleSearchChange = useDebouncedCallback((value: string) => {
        setDebouncedSearch(value);
    }, 300);

    const lowerSearch = debouncedSearch.toLowerCase();

    const filteredWorkflowProjects = useMemo(
        () =>
            (projects ?? []).filter(
                (project) =>
                    project.id != null &&
                    (project.projectWorkflowIds?.length ?? 0) > 0 &&
                    project.name.toLowerCase().includes(lowerSearch)
            ),
        [projects, lowerSearch]
    );

    const filteredAiAgents = useMemo(
        () =>
            (aiAgentsData?.aiAgents ?? []).filter(
                (aiAgent) => aiAgent != null && aiAgent.title.toLowerCase().includes(lowerSearch)
            ),
        [aiAgentsData, lowerSearch]
    );

    const selectedWorkflowProject = useMemo(() => {
        if (selectedProjectId == null) {
            return null;
        }

        return projects?.find((project) => String(project.id) === selectedProjectId) ?? null;
    }, [projects, selectedProjectId]);

    const filteredWorkflows = useMemo<WorkflowResourcePickerSelectionI[]>(() => {
        if (selectedProjectId == null || !projectWorkflows) {
            return [];
        }

        return projectWorkflows
            .filter(
                (workflow) =>
                    workflow.id != null &&
                    workflow.projectWorkflowId != null &&
                    (workflow.label ?? '').toLowerCase().includes(lowerSearch)
            )
            .map((workflow) => ({
                id: workflow.id!,
                kind: 'workflow' as const,
                name: workflow.label || workflow.id!,
                projectId: selectedProjectId,
                projectWorkflowId: workflow.projectWorkflowId!,
            }));
    }, [lowerSearch, projectWorkflows, selectedProjectId]);

    const showsWorkflowProjects =
        workflowsAvailable &&
        ((menuPath.length === 1 && menuPath[0] === 'workflows') || (menuPath.length === 0 && debouncedSearch !== ''));

    const showsAiAgents = menuPath[0] === 'aiAgents' || (menuPath.length === 0 && debouncedSearch !== '');

    const isRootMenu = menuPath.length === 0 && debouncedSearch === '';

    const resetSearch = () => {
        setSearch('');
        setDebouncedSearch('');
        setAiAgentsShowCount(SECTION_INITIAL_CAP);
        setResourceShowCounts({});
        setWorkflowsShowCount(SECTION_INITIAL_CAP);
    };

    const navigateTo = (path: MenuPathType) => {
        setMenuPath(path);

        resetSearch();
    };

    const handleOpenChange = (nextOpen: boolean) => {
        setUncontrolledOpen(nextOpen);

        if (!nextOpen) {
            setMenuPath([]);

            resetSearch();
        }

        onOpenChange?.(nextOpen);
    };

    const handleSelectAiAgent = (aiAgentId: string, title: string) => {
        onSelect({id: aiAgentId, kind: 'aiAgent', name: title});

        handleOpenChange(false);
    };

    const handleSelectResource = (resource: ResourceResourcePickerSelectionI) => {
        onSelect(resource);

        handleOpenChange(false);
    };

    const handleSelectWorkflow = (workflow: WorkflowResourcePickerSelectionI) => {
        onSelect(workflow);

        handleOpenChange(false);
    };

    return (
        <Popover onOpenChange={handleOpenChange} open={open}>
            <PopoverTrigger asChild>{trigger}</PopoverTrigger>

            <PopoverContent align="start" className="w-72 p-0">
                <Command shouldFilter={false}>
                    <div className="mt-1 pb-3">
                        <CommandInput
                            className="!border-0 !ring-0 !outline-none focus:!border-0 focus:!ring-0 focus:!outline-none"
                            onValueChange={(value) => {
                                setSearch(value);
                                handleSearchChange(value);
                            }}
                            placeholder={menuPath[0] === 'tools' ? 'Search tools…' : 'Search resources…'}
                            value={search}
                        />
                    </div>

                    <CommandList className="max-h-[min(28rem,calc(var(--radix-popover-content-available-height)-4.5rem))]">
                        {isRootMenu ? (
                            <CommandGroup>
                                {workflowsAvailable && (
                                    <CommandItem
                                        className="cursor-pointer"
                                        onSelect={() => navigateTo(['workflows'])}
                                        value="root-workflows"
                                    >
                                        <WorkflowIcon className="mr-2 size-3.5" />

                                        <span className="flex-1">Workflows</span>

                                        <ChevronRightIcon className="size-3.5 text-muted-foreground" />
                                    </CommandItem>
                                )}

                                <CommandItem onSelect={() => navigateTo(['aiAgents'])} value="root-ai-agents">
                                    <BotIcon className="mr-2 size-3.5" />

                                    <span className="flex-1">AI Agents</span>

                                    <ChevronRightIcon className="size-3.5 text-muted-foreground" />
                                </CommandItem>

                                {availableResourceKinds.map((kind) => {
                                    const {icon: ResourceIcon, pluralLabel} = AI_HUB_RESOURCES[kind];

                                    return (
                                        <CommandItem
                                            className="cursor-pointer"
                                            key={`root-${kind}`}
                                            onSelect={() => navigateTo([kind])}
                                            value={`root-${kind}`}
                                        >
                                            <ResourceIcon className="mr-2 size-3.5" />

                                            <span className="flex-1">{pluralLabel}</span>

                                            <ChevronRightIcon className="size-3.5 text-muted-foreground" />
                                        </CommandItem>
                                    );
                                })}

                                <CommandItem
                                    className="cursor-pointer"
                                    onSelect={() => navigateTo(['tools'])}
                                    value="root-tools"
                                >
                                    <WrenchIcon className="mr-2 size-3.5" />

                                    <span className="flex-1">Tools</span>

                                    <ChevronRightIcon className="size-3.5 text-muted-foreground" />
                                </CommandItem>
                            </CommandGroup>
                        ) : (
                            <>
                                {menuPath.length > 0 && (
                                    <CommandGroup>
                                        <CommandItem
                                            className="cursor-pointer"
                                            onSelect={() => navigateTo(menuPath.length === 2 ? ['workflows'] : [])}
                                            value="back-to-root"
                                        >
                                            <ChevronLeftIcon className="mr-2 size-3.5" />

                                            <span className="flex-1 text-muted-foreground">Back</span>
                                        </CommandItem>
                                    </CommandGroup>
                                )}

                                {menuPath[0] === 'tools' && (
                                    <ChatToolsBranch
                                        onClose={() => handleOpenChange(false)}
                                        search={lowerSearch}
                                        workspaceId={workspaceId}
                                    />
                                )}

                                {showsAiAgents && (
                                    <CommandGroup heading="AI Agents">
                                        {filteredAiAgents.length === 0 && (
                                            <EmptyMessage>
                                                {aiAgentsLoading ? 'Loading…' : 'No AI Agents.'}
                                            </EmptyMessage>
                                        )}

                                        {filteredAiAgents.slice(0, aiAgentsShowCount).map((aiAgent) => (
                                            <CommandItem
                                                key={`ai-agent-${aiAgent.id}`}
                                                onSelect={() => handleSelectAiAgent(aiAgent.id, aiAgent.title)}
                                                value={`ai-agent-${aiAgent.id}-${aiAgent.title}`}
                                            >
                                                <BotIcon className="mr-2 size-3.5" />

                                                {aiAgent.title}
                                            </CommandItem>
                                        ))}

                                        {filteredAiAgents.length > aiAgentsShowCount && (
                                            <CommandItem
                                                key="ai-agents-show-more"
                                                onSelect={() =>
                                                    setAiAgentsShowCount((count) => count + SECTION_EXPAND_INCREMENT)
                                                }
                                                value="ai-agents-show-more"
                                            >
                                                <span className="text-xs text-muted-foreground">
                                                    {`Show ${Math.min(SECTION_EXPAND_INCREMENT, filteredAiAgents.length - aiAgentsShowCount)} more…`}
                                                </span>
                                            </CommandItem>
                                        )}
                                    </CommandGroup>
                                )}

                                {showsWorkflowProjects && (
                                    <CommandGroup heading="Workflows (pick a project)">
                                        {filteredWorkflowProjects.length === 0 && (
                                            <EmptyMessage>
                                                {projectsLoading ? 'Loading…' : 'No projects with workflows.'}
                                            </EmptyMessage>
                                        )}

                                        {filteredWorkflowProjects.map((project) => (
                                            <CommandItem
                                                className="cursor-pointer"
                                                key={`workflow-project-${project.id}`}
                                                onSelect={() => navigateTo(['workflows', String(project.id)])}
                                                value={`workflow-project-${project.id}-${project.name}`}
                                            >
                                                <WorkflowIcon className="mr-2 size-3.5" />

                                                <span className="flex-1">{project.name}</span>

                                                <span className="mr-2 text-xs text-muted-foreground">
                                                    {project.projectWorkflowIds?.length ?? 0}
                                                </span>

                                                <ChevronRightIcon className="size-3.5 text-muted-foreground" />
                                            </CommandItem>
                                        ))}
                                    </CommandGroup>
                                )}

                                {availableResourceKinds.filter(isResourceKindShown).map((kind) => (
                                    <ResourcePickerResourceSection
                                        key={kind}
                                        kind={kind}
                                        onSelect={handleSelectResource}
                                        onShowMore={() =>
                                            setResourceShowCounts((showCounts) => ({
                                                ...showCounts,
                                                [kind]:
                                                    (showCounts[kind] ?? SECTION_INITIAL_CAP) +
                                                    SECTION_EXPAND_INCREMENT,
                                            }))
                                        }
                                        search={lowerSearch}
                                        section={resourceSections[kind]}
                                        showCount={resourceShowCounts[kind] ?? SECTION_INITIAL_CAP}
                                    />
                                ))}

                                {selectedProjectId != null && (
                                    <CommandGroup
                                        heading={`Workflows in ${selectedWorkflowProject?.name ?? selectedProjectId}`}
                                    >
                                        {filteredWorkflows.length === 0 ? (
                                            <EmptyMessage>
                                                {projectWorkflowsLoading ? 'Loading…' : 'No workflows.'}
                                            </EmptyMessage>
                                        ) : (
                                            <>
                                                {filteredWorkflows.slice(0, workflowsShowCount).map((workflow) => (
                                                    <CommandItem
                                                        className="cursor-pointer"
                                                        key={`workflow-${workflow.id}`}
                                                        onSelect={() => handleSelectWorkflow(workflow)}
                                                        value={`workflow-${workflow.id}-${workflow.name}`}
                                                    >
                                                        <WorkflowIcon className="mr-2 size-3.5" />

                                                        {workflow.name}
                                                    </CommandItem>
                                                ))}

                                                {filteredWorkflows.length > workflowsShowCount && (
                                                    <CommandItem
                                                        className="cursor-pointer"
                                                        key="workflows-show-more"
                                                        onSelect={() =>
                                                            setWorkflowsShowCount(
                                                                (count) => count + SECTION_EXPAND_INCREMENT
                                                            )
                                                        }
                                                        value="workflows-show-more"
                                                    >
                                                        <span className="text-xs text-muted-foreground">
                                                            {`Show ${Math.min(SECTION_EXPAND_INCREMENT, filteredWorkflows.length - workflowsShowCount)} more…`}
                                                        </span>
                                                    </CommandItem>
                                                )}
                                            </>
                                        )}
                                    </CommandGroup>
                                )}
                            </>
                        )}
                    </CommandList>
                </Command>
            </PopoverContent>
        </Popover>
    );
};

export default ResourcePickerMenu;
