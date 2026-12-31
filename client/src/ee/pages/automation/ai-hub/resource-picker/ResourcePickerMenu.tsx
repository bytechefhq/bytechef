import LoadingIcon from '@/components/LoadingIcon';
import {Command, CommandGroup, CommandInput, CommandItem, CommandList} from '@/components/ui/command';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import ChatToolsBranch from '@/ee/pages/automation/ai-hub/resource-picker/ChatToolsBranch';
import {
    PICKER_ENTRIES,
    PICKER_GROUPS,
    PICKER_KINDS,
    type PickerEntryType,
    type PickerGroupType,
    type PickerKindType,
    ROOT_PICKER_ENTRIES,
    isPickerGroup,
} from '@/ee/pages/automation/ai-hub/resource-picker/pickerKinds';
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
import {BotIcon, ChevronLeftIcon, ChevronRightIcon, WorkflowIcon} from 'lucide-react';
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

interface ProjectMenuStepI {
    projectId: string;
}

type MenuStepType = PickerEntryType | ProjectMenuStepI;

const EmptyMessage = ({children}: {children: ReactNode}) => (
    <div className="py-6 text-center text-sm text-muted-foreground">{children}</div>
);

const EmptyOrLoading = ({loading, message}: {loading: boolean; message: string}) =>
    loading ? <AiHubViewerLoading className="py-6" label="Loading…" /> : <EmptyMessage>{message}</EmptyMessage>;

const filterPickerItems = (items: AiHubResourcePickerItemI[], search: string) =>
    items.filter((item) => item.name.toLowerCase().includes(search));

const toSelection = (kind: PickerKindType, {id, language, name}: AiHubResourcePickerItemI) =>
    kind === 'codeWorkflow' ? {id, kind, language: language!, name} : {id, kind, name};

const matchesWordStart = (label: string, search: string) => ` ${label.toLowerCase()}`.includes(` ${search}`);

interface MenuEntryItemProps {
    entry: PickerEntryType;
    onSelect: () => void;
}

const MenuEntryItem = ({entry, onSelect}: MenuEntryItemProps) => {
    const {icon: EntryIcon, pluralLabel} = PICKER_ENTRIES[entry];

    return (
        <CommandItem className="cursor-pointer" onSelect={onSelect} value={`entry-${entry}`}>
            <EntryIcon className="mr-2 size-3.5" />

            <span className="flex-1">{pluralLabel}</span>

            <ChevronRightIcon className="size-3.5 text-muted-foreground" />
        </CommandItem>
    );
};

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
    const [menuPath, setMenuPath] = useState<MenuStepType[]>([]);
    const [aiAgentsShowCount, setAiAgentsShowCount] = useState(SECTION_INITIAL_CAP);
    const [resourceShowCounts, setResourceShowCounts] = useState<Partial<Record<PickerKindType, number>>>({});
    const [workflowsShowCount, setWorkflowsShowCount] = useState(SECTION_INITIAL_CAP);

    const developmentEnvironment = useEnvironmentStore(
        (state) => state.currentEnvironmentId === DEVELOPMENT_ENVIRONMENT
    );

    const open = controlledOpen ?? uncontrolledOpen;
    const currentStep = menuPath.at(-1);
    const selectedProjectId = typeof currentStep === 'object' ? currentStep.projectId : undefined;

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

    const root = currentStep === undefined;
    const group = isPickerGroup(currentStep) ? currentStep : undefined;
    const searching = debouncedSearch !== '';
    const searchingSections = searching && (root || group !== undefined);

    const getGroupKinds = (pickerGroup: PickerGroupType) =>
        availableKinds.filter((kind) => PICKER_GROUPS[pickerGroup].kinds.includes(kind));

    const reachableKinds = group ? getGroupKinds(group) : availableKinds;

    const isResourceKindShown = (kind: PickerKindType) =>
        availableKinds.includes(kind) && (currentStep === kind || (searchingSections && reachableKinds.includes(kind)));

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

    const workflowProjectsReachable = developmentEnvironment && (root || group === 'workflows');

    const showsWorkflowProjects =
        workflowProjectsReachable &&
        (searching ? projectsError || filteredWorkflowProjects.length > 0 : group === 'workflows');

    const showsAiAgents =
        developmentEnvironment &&
        (currentStep === 'aiAgents' || (root && searching && (aiAgentsError || filteredAiAgents.length > 0)));

    const rootEntries = ROOT_PICKER_ENTRIES.flatMap<PickerEntryType>((entry) => {
        if (entry === 'tools' || (developmentEnvironment && (entry === 'aiAgents' || entry === 'workflows'))) {
            return [entry];
        }

        if (isPickerGroup(entry)) {
            const groupKinds = getGroupKinds(entry);

            return groupKinds.length > 1 ? [entry] : groupKinds;
        }

        return availableKinds.filter((kind) => kind === entry);
    });

    const searchedEntries = root ? [...new Set([...rootEntries, ...availableKinds])] : reachableKinds;

    const matchingEntries = searchingSections
        ? searchedEntries.filter((entry) => matchesWordStart(PICKER_ENTRIES[entry].pluralLabel, lowerSearch))
        : [];

    let menuEntries: PickerEntryType[] = matchingEntries;

    if (!searching) {
        menuEntries = root ? rootEntries : group ? reachableKinds : [];
    }

    const shownKinds = availableKinds.filter(isResourceKindShown);

    const visibleKinds = shownKinds.filter((kind) => {
        const {isError, items} = resourceSections[kind];

        return !searchingSections || isError || filterPickerItems(items, lowerSearch).length > 0;
    });

    const searchedOlderKinds = searchingSections
        ? shownKinds.filter((kind) => !visibleKinds.includes(kind) && resourceSections[kind].onLoadMore)
        : [];

    const searchLoading =
        searchingSections &&
        ((root && aiAgentsLoading) ||
            (workflowProjectsReachable && projectsLoading) ||
            shownKinds.some((kind) => resourceSections[kind].isLoading));

    const nothingFound =
        searchingSections &&
        !searchLoading &&
        !showsAiAgents &&
        !showsWorkflowProjects &&
        menuEntries.length === 0 &&
        visibleKinds.length === 0;

    const resetSearch = () => {
        setSearch('');
        setDebouncedSearch('');
        setAiAgentsShowCount(SECTION_INITIAL_CAP);
        setResourceShowCounts({});
        setWorkflowsShowCount(SECTION_INITIAL_CAP);
    };

    const navigateTo = (path: MenuStepType[]) => {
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
                            placeholder={currentStep === 'tools' ? 'Search tools…' : 'Search resources…'}
                            value={search}
                        />
                    </div>

                    <CommandList className="max-h-[min(36rem,calc(var(--radix-popover-content-available-height)-4.5rem))] [&::-webkit-scrollbar]:w-1.5 [&::-webkit-scrollbar-thumb]:rounded-full [&::-webkit-scrollbar-thumb]:bg-muted-foreground/40">
                        {menuPath.length > 0 && (
                            <CommandGroup>
                                <CommandItem
                                    className="cursor-pointer"
                                    onSelect={() => navigateTo(menuPath.slice(0, -1))}
                                    value="back-to-root"
                                >
                                    <ChevronLeftIcon className="mr-2 size-3.5" />

                                    <span className="flex-1 text-muted-foreground">Back</span>
                                </CommandItem>
                            </CommandGroup>
                        )}

                        {menuEntries.length > 0 && (
                            <CommandGroup heading={group && PICKER_GROUPS[group].pluralLabel}>
                                {menuEntries.map((entry) => (
                                    <MenuEntryItem
                                        entry={entry}
                                        key={entry}
                                        onSelect={() => navigateTo([...menuPath, entry])}
                                    />
                                ))}
                            </CommandGroup>
                        )}

                        {currentStep === 'tools' && (
                            <ChatToolsBranch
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
                                        message={aiAgentsError ? 'Failed to load AI Agents.' : 'No AI Agents.'}
                                    />
                                )}

                                {filteredAiAgents.slice(0, aiAgentsShowCount).map((aiAgent) => (
                                    <CommandItem
                                        key={`ai-agent-${aiAgent.id}`}
                                        onSelect={() =>
                                            handleSelect({id: aiAgent.id, kind: 'aiAgent', name: aiAgent.title})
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
                                    <EmptyOrLoading
                                        loading={projectsLoading}
                                        message={
                                            projectsError ? 'Failed to load projects.' : 'No projects with workflows.'
                                        }
                                    />
                                )}

                                {filteredWorkflowProjects.map((project) => (
                                    <CommandItem
                                        className="cursor-pointer"
                                        key={`workflow-project-${project.id}`}
                                        onSelect={() => navigateTo(['workflows', {projectId: String(project.id)}])}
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
                                        [kind]: (showCounts[kind] ?? SECTION_INITIAL_CAP) + SECTION_EXPAND_INCREMENT,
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
                                    <EmptyOrLoading loading={projectWorkflowsLoading} message="No workflows." />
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
                                                    setWorkflowsShowCount((count) => count + SECTION_EXPAND_INCREMENT)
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
                    </CommandList>
                </Command>
            </PopoverContent>
        </Popover>
    );
};

export default ResourcePickerMenu;
