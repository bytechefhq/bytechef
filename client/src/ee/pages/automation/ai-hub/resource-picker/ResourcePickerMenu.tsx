import LoadingIcon from '@/components/LoadingIcon';
import {Command, CommandGroup, CommandInput, CommandItem, CommandList} from '@/components/ui/command';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import AddMcpServerDialog from '@/ee/pages/automation/ai-hub/components/AddMcpServerDialog';
import ChatToolsBranch from '@/ee/pages/automation/ai-hub/resource-picker/ChatToolsBranch';
import {PICKER_KINDS, type PickerKindType} from '@/ee/pages/automation/ai-hub/resource-picker/pickerKinds';
import useAvailablePickerKinds from '@/ee/pages/automation/ai-hub/resource-picker/useAvailablePickerKinds';
import useAiHubResourcePickerItems, {
    AiHubResourcePickerItemI,
    AiHubResourcePickerSectionI,
} from '@/ee/pages/automation/ai-hub/resources/useAiHubResourcePickerItems';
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

export interface CodeWorkflowResourcePickerSelectionI {
    id: string;
    kind: 'codeWorkflow';
    language: string;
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
    kind: Exclude<PickerKindType, 'codeWorkflow'>;
    name: string;
}

export type ResourcePickerSelectionType =
    | AiAgentResourcePickerSelectionI
    | CodeWorkflowResourcePickerSelectionI
    | ResourceResourcePickerSelectionI
    | WorkflowResourcePickerSelectionI;

export interface ResourcePickerMenuPropsI {
    workspaceId: number;
    open?: boolean;
    trigger: ReactNode;
    onOpenChange?: (open: boolean) => void;
    onSelect: (selection: ResourcePickerSelectionType) => void;
}

const SECTION_INITIAL_CAP = 20;
const SECTION_EXPAND_INCREMENT = 50;

type MenuPathType = [] | ['aiAgents'] | ['workflows'] | ['workflows', string] | ['tools'] | [PickerKindType];

const EmptyMessage = ({children}: {children: ReactNode}) => (
    <div className="py-6 text-center text-sm text-muted-foreground">{children}</div>
);

const EmptyOrLoading = ({loading, message}: {loading: boolean; message: string}) =>
    loading ? <AiHubViewerLoading className="py-6" label="Loading…" /> : <EmptyMessage>{message}</EmptyMessage>;

const filterPickerItems = (items: AiHubResourcePickerItemI[], search: string) =>
    items.filter((item) => item.name.toLowerCase().includes(search));

const toSelection = (kind: PickerKindType, {id, language, name}: AiHubResourcePickerItemI) =>
    kind === 'codeWorkflow' ? {id, kind, language: language!, name} : {id, kind, name};

interface LoadMoreItemProps {
    isLoadingMore?: boolean;
    kind: PickerKindType;
    onLoadMore: () => void;
}

const LoadMoreItem = ({isLoadingMore, kind, onLoadMore}: LoadMoreItemProps) => (
    <CommandItem className="cursor-pointer" disabled={isLoadingMore} onSelect={onLoadMore} value={`${kind}-load-more`}>
        {isLoadingMore && <LoadingIcon className="m-0" />}

        <span className="text-xs text-muted-foreground">
            {isLoadingMore ? 'Loading…' : `Load older ${PICKER_KINDS[kind].pluralLabel}…`}
        </span>
    </CommandItem>
);

interface ResourcePickerResourceSectionProps {
    kind: PickerKindType;
    onSelect: (selection: ResourcePickerSelectionType) => void;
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
    const {icon: ResourceIcon, pluralLabel} = PICKER_KINDS[kind];

    const items = filterPickerItems(section.items, search);

    let emptyMessage = `No ${pluralLabel}.`;

    if (section.isError) {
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
            {items.length === 0 && <EmptyOrLoading loading={section.isLoading} message={emptyMessage} />}

            {items.slice(0, showCount).map((item) => (
                <CommandItem
                    className="cursor-pointer"
                    key={`${kind}-${item.id}`}
                    onSelect={() => onSelect(toSelection(kind, item))}
                    value={`${kind}-${item.id}-${item.name}`}
                >
                    <ResourceIcon className="mr-2 size-3.5" />

                    <span className="min-w-0 flex-1 truncate">{item.name}</span>

                    {item.detail && <span className="shrink-0 text-xs text-muted-foreground">{item.detail}</span>}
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
                <LoadMoreItem isLoadingMore={section.isLoadingMore} kind={kind} onLoadMore={handleLoadMore} />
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
    const [addMcpServerOpen, setAddMcpServerOpen] = useState(false);
    const [aiAgentsShowCount, setAiAgentsShowCount] = useState(SECTION_INITIAL_CAP);
    const [resourceShowCounts, setResourceShowCounts] = useState<Partial<Record<PickerKindType, number>>>({});
    const [workflowsShowCount, setWorkflowsShowCount] = useState(SECTION_INITIAL_CAP);

    const developmentEnvironment = useEnvironmentStore(
        (state) => state.currentEnvironmentId === DEVELOPMENT_ENVIRONMENT
    );

    const open = controlledOpen ?? uncontrolledOpen;
    const selectedProjectId = menuPath.length === 2 ? menuPath[1] : undefined;

    const {
        data: projects,
        isError: projectsError,
        isLoading: projectsLoading,
    } = useGetWorkspaceProjectsQuery(
        {id: workspaceId},
        open && developmentEnvironment && isWorkspaceIdKnown(workspaceId)
    );

    const {
        data: aiAgentsData,
        isError: aiAgentsError,
        isLoading: aiAgentsLoading,
    } = useAiAgentsQuery(
        {workspaceId: String(workspaceId)},
        {enabled: open && developmentEnvironment && isWorkspaceIdKnown(workspaceId)}
    );

    const {data: projectWorkflows, isLoading: projectWorkflowsLoading} = useGetProjectWorkflowsQuery(
        Number(selectedProjectId ?? 0),
        open && selectedProjectId != null
    );

    const availableKinds = useAvailablePickerKinds();

    const isRootSearch = menuPath.length === 0 && debouncedSearch !== '';

    const isResourceKindShown = (kind: PickerKindType) =>
        availableKinds.includes(kind) && (menuPath[0] === kind || isRootSearch);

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
        developmentEnvironment &&
        ((menuPath.length === 1 && menuPath[0] === 'workflows') ||
            (isRootSearch && (projectsError || filteredWorkflowProjects.length > 0)));

    const showsAiAgents =
        developmentEnvironment &&
        (menuPath[0] === 'aiAgents' || (isRootSearch && (aiAgentsError || filteredAiAgents.length > 0)));

    const shownKinds = availableKinds.filter(isResourceKindShown);

    const visibleKinds = shownKinds.filter((kind) => {
        const {isError, items} = resourceSections[kind];

        return !isRootSearch || isError || filterPickerItems(items, lowerSearch).length > 0;
    });

    const searchedOlderKinds = isRootSearch
        ? shownKinds.filter((kind) => !visibleKinds.includes(kind) && resourceSections[kind].onLoadMore)
        : [];

    const searchLoading =
        isRootSearch &&
        (aiAgentsLoading || projectsLoading || shownKinds.some((kind) => resourceSections[kind].isLoading));

    const nothingFound =
        isRootSearch && !searchLoading && !showsAiAgents && !showsWorkflowProjects && visibleKinds.length === 0;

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

    const handleSelect = (selection: ResourcePickerSelectionType) => {
        onSelect(selection);

        handleOpenChange(false);
    };

    return (
        <>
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

                        <CommandList className="max-h-[min(36rem,calc(var(--radix-popover-content-available-height)-4.5rem))] [&::-webkit-scrollbar]:w-1.5 [&::-webkit-scrollbar-thumb]:rounded-full [&::-webkit-scrollbar-thumb]:bg-muted-foreground/40">
                            {isRootMenu ? (
                                <CommandGroup>
                                    {developmentEnvironment && (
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

                                    {developmentEnvironment && (
                                        <CommandItem onSelect={() => navigateTo(['aiAgents'])} value="root-ai-agents">
                                            <BotIcon className="mr-2 size-3.5" />

                                            <span className="flex-1">AI Agents</span>

                                            <ChevronRightIcon className="size-3.5 text-muted-foreground" />
                                        </CommandItem>
                                    )}

                                    {availableKinds.map((kind) => {
                                        const {icon: ResourceIcon, pluralLabel} = PICKER_KINDS[kind];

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
                                            onAddMcpServer={() => {
                                                handleOpenChange(false);

                                                setAddMcpServerOpen(true);
                                            }}
                                            onClose={() => handleOpenChange(false)}
                                            search={lowerSearch}
                                            workspaceId={workspaceId}
                                        />
                                    )}

                                    {showsAiAgents && (
                                        <CommandGroup heading="AI Agents">
                                            {filteredAiAgents.length === 0 && (
                                                <EmptyOrLoading
                                                    loading={aiAgentsLoading}
                                                    message={
                                                        aiAgentsError ? 'Failed to load AI Agents.' : 'No AI Agents.'
                                                    }
                                                />
                                            )}

                                            {filteredAiAgents.slice(0, aiAgentsShowCount).map((aiAgent) => (
                                                <CommandItem
                                                    key={`ai-agent-${aiAgent.id}`}
                                                    onSelect={() =>
                                                        handleSelect({
                                                            id: aiAgent.id,
                                                            kind: 'aiAgent',
                                                            name: aiAgent.title,
                                                        })
                                                    }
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
                                                        setAiAgentsShowCount(
                                                            (count) => count + SECTION_EXPAND_INCREMENT
                                                        )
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
                                                <EmptyOrLoading
                                                    loading={projectsLoading}
                                                    message={
                                                        projectsError
                                                            ? 'Failed to load projects.'
                                                            : 'No projects with workflows.'
                                                    }
                                                />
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

                                    {visibleKinds.map((kind) => (
                                        <ResourcePickerResourceSection
                                            key={kind}
                                            kind={kind}
                                            onSelect={handleSelect}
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

                                    {searchLoading && <AiHubViewerLoading className="py-6" label="Searching…" />}

                                    {nothingFound && <EmptyMessage>No matching resources.</EmptyMessage>}

                                    {searchedOlderKinds.length > 0 && (
                                        <CommandGroup>
                                            {searchedOlderKinds.map((kind) => (
                                                <LoadMoreItem
                                                    isLoadingMore={resourceSections[kind].isLoadingMore}
                                                    key={kind}
                                                    kind={kind}
                                                    onLoadMore={() => resourceSections[kind].onLoadMore?.()}
                                                />
                                            ))}
                                        </CommandGroup>
                                    )}

                                    {selectedProjectId != null && (
                                        <CommandGroup
                                            heading={`Workflows in ${selectedWorkflowProject?.name ?? selectedProjectId}`}
                                        >
                                            {filteredWorkflows.length === 0 ? (
                                                <EmptyOrLoading
                                                    loading={projectWorkflowsLoading}
                                                    message="No workflows."
                                                />
                                            ) : (
                                                <>
                                                    {filteredWorkflows.slice(0, workflowsShowCount).map((workflow) => (
                                                        <CommandItem
                                                            className="cursor-pointer"
                                                            key={`workflow-${workflow.id}`}
                                                            onSelect={() => handleSelect(workflow)}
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

            {addMcpServerOpen && <AddMcpServerDialog onClose={() => setAddMcpServerOpen(false)} />}
        </>
    );
};

export default ResourcePickerMenu;
