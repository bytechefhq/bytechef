import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuPortal,
    DropdownMenuSeparator,
    DropdownMenuSub,
    DropdownMenuSubContent,
    DropdownMenuSubTrigger,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import {type AiProviderCatalogQuery, ReasoningEffort, useAiProviderCatalogQuery} from '@/shared/middleware/graphql';
import {AI_PROVIDERS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {
    BotIcon,
    BrainCircuitIcon,
    CheckIcon,
    ChevronDownIcon,
    GaugeIcon,
    PlusIcon,
    SettingsIcon,
    TriangleAlertIcon,
    WorkflowIcon,
} from 'lucide-react';
import {useMemo, useState} from 'react';
import InlineSVG from 'react-inlinesvg';
import {useNavigate} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

export interface ModelPickerPersonalAgentI {
    id: number;
    name: string;
    title: string | null;
}

export interface ModelPickerWorkflowChatI {
    label: string;
    workflowExecutionId: string;
}

export interface ModelPickerPropsI {
    agentDefaultModel?: string | null;
    agentDefaultProvider?: string | null;
    defaultModel?: string | null;
    defaultProvider?: string | null;
    environment: number;
    iconOnly?: boolean;
    layout?: 'compact' | 'full';
    onChange: (provider: string | null, model: string | null) => void;
    onReasoningEffortChange?: (reasoningEffort: ReasoningEffort | null) => void;
    onSelectPersonalAgent?: (agentId: number) => void;
    onSelectWorkflowChat?: (workflowExecutionId: string, label: string) => void;
    personalAgents?: ModelPickerPersonalAgentI[];
    workflowChats?: ModelPickerWorkflowChatI[];
    selectedModel: string | null;
    selectedProvider: string | null;
    selectedReasoningEffort?: ReasoningEffort | null;
    workspaceDefaultLabel?: string;
}

const REASONING_EFFORT_LABELS: Record<ReasoningEffort, string> = {
    [ReasoningEffort.Extra]: 'Extra',
    [ReasoningEffort.High]: 'High',
    [ReasoningEffort.Low]: 'Low',
    [ReasoningEffort.Max]: 'Max',
    [ReasoningEffort.Medium]: 'Medium',
    [ReasoningEffort.Off]: 'Off',
};

const MAX_REASONING_EFFORT_WARNING = 'Highest usage';

const getReasoningEffortLabel = (reasoningEffort: ReasoningEffort | null) =>
    reasoningEffort != null ? REASONING_EFFORT_LABELS[reasoningEffort] : 'Default';

const getReasoningEffortAriaLabel = (reasoningEffort: ReasoningEffort | null) => {
    const label = getReasoningEffortLabel(reasoningEffort);

    if (reasoningEffort === ReasoningEffort.Medium) {
        return `${label}, Recommended`;
    }

    if (reasoningEffort === ReasoningEffort.Max) {
        return `${label}, ${MAX_REASONING_EFFORT_WARNING}`;
    }

    return label;
};

const isPresent = <T,>(value: T | null): value is T => value != null;

type AiProviderCatalogItemType = NonNullable<AiProviderCatalogQuery['aiProviderCatalog'][number]>;

const getReasoningEffortChoices = (
    provider: AiProviderCatalogItemType | undefined,
    modelName: string
): ReasoningEffort[] => {
    const model = provider?.models.find((candidate) => candidate.name === modelName);

    if (provider == null || model?.supportsReasoningEffort === false) {
        return [];
    }

    return model?.supportsReasoningEffortOff
        ? [ReasoningEffort.Off, ...provider.reasoningEffortLevels]
        : provider.reasoningEffortLevels;
};

const supportsReasoningEffort = (
    provider: AiProviderCatalogItemType,
    modelName: string | null | undefined,
    reasoningEffort: ReasoningEffort
): boolean => {
    if (reasoningEffort === ReasoningEffort.Off) {
        const model = provider.models.find((candidate) => candidate.name === modelName);

        return model?.supportsReasoningEffortOff === true;
    }

    return provider.reasoningEffortLevels.includes(reasoningEffort);
};

const ModelPicker = ({
    agentDefaultModel,
    agentDefaultProvider,
    defaultModel,
    defaultProvider,
    environment,
    iconOnly = false,
    layout = 'compact',
    onChange,
    onReasoningEffortChange,
    onSelectPersonalAgent,
    onSelectWorkflowChat,
    personalAgents,
    selectedModel,
    selectedProvider,
    selectedReasoningEffort = null,
    workflowChats,
    workspaceDefaultLabel,
}: ModelPickerPropsI) => {
    const [open, setOpen] = useState(false);
    const [searchQuery, setSearchQuery] = useState('');
    const [modelByIdProvider, setModelByIdProvider] = useState<string | null>(null);
    const [modelByIdValue, setModelByIdValue] = useState('');

    const navigate = useNavigate();

    const queryEnabled = environment >= 0;

    const {data: catalogData} = useAiProviderCatalogQuery(
        {environment: environment >= 0 ? String(environment) : ''},
        {enabled: queryEnabled}
    );

    const providers = useMemo(() => (catalogData?.aiProviderCatalog ?? []).filter(isPresent), [catalogData]);

    const sortedProviders = useMemo(() => {
        const query = searchQuery.trim().toLowerCase();
        const filtered = query
            ? providers.filter((provider) => provider.name.toLowerCase().includes(query))
            : providers;

        return [...filtered]
            .sort((first, second) => first.name.localeCompare(second.name))
            .map((provider) => ({
                ...provider,
                models: [...provider.models].sort((first, second) =>
                    (first.label || first.name).localeCompare(second.label || second.name, undefined, {
                        numeric: true,
                        sensitivity: 'base',
                    })
                ),
            }));
    }, [providers, searchQuery]);

    const showPersonalAgentsSection = onSelectPersonalAgent != null && (personalAgents?.length ?? 0) > 0;

    const sortedPersonalAgents = useMemo(() => {
        if (!showPersonalAgentsSection || personalAgents == null) {
            return [];
        }

        const query = searchQuery.trim().toLowerCase();
        const filtered = query
            ? personalAgents.filter(
                  (agent) =>
                      (agent.title ?? '').toLowerCase().includes(query) || agent.name.toLowerCase().includes(query)
              )
            : personalAgents;

        return [...filtered].sort((first, second) =>
            (first.title ?? first.name).localeCompare(second.title ?? second.name)
        );
    }, [personalAgents, searchQuery, showPersonalAgentsSection]);

    const showWorkflowChatsSection = onSelectWorkflowChat != null && (workflowChats?.length ?? 0) > 0;

    const sortedWorkflowChats = useMemo(() => {
        if (!showWorkflowChatsSection || workflowChats == null) {
            return [];
        }

        const query = searchQuery.trim().toLowerCase();
        const filtered = query
            ? workflowChats.filter((chat) => chat.label.toLowerCase().includes(query))
            : workflowChats;

        return [...filtered].sort((first, second) => first.label.localeCompare(second.label));
    }, [searchQuery, showWorkflowChatsSection, workflowChats]);

    const triggerContent = useMemo(() => {
        if (selectedProvider && selectedModel) {
            const provider = providers.find((candidate) => candidate.key === selectedProvider);
            const model = provider?.models.find((candidate) => candidate.name === selectedModel);

            return {icon: provider?.icon ?? null, label: model?.label || selectedModel};
        }

        if (agentDefaultProvider && agentDefaultModel) {
            const provider = providers.find((candidate) => candidate.key === agentDefaultProvider);
            const model = provider?.models.find((candidate) => candidate.name === agentDefaultModel);

            return {icon: provider?.icon ?? null, label: model?.label || agentDefaultModel};
        }

        if (defaultProvider && defaultModel) {
            const provider = providers.find((candidate) => candidate.key === defaultProvider);
            const model = provider?.models.find((candidate) => candidate.name === defaultModel);

            return {icon: provider?.icon ?? null, label: model?.label || defaultModel};
        }

        return {icon: null, label: workspaceDefaultLabel ?? 'Select model'};
    }, [
        agentDefaultModel,
        agentDefaultProvider,
        defaultModel,
        defaultProvider,
        providers,
        selectedModel,
        selectedProvider,
        workspaceDefaultLabel,
    ]);

    const effectiveSelection = useMemo(() => {
        if (selectedProvider && selectedModel) {
            return {model: selectedModel, provider: selectedProvider};
        }

        if (agentDefaultProvider && agentDefaultModel) {
            return {model: agentDefaultModel, provider: agentDefaultProvider};
        }

        if (defaultProvider && defaultModel) {
            return {model: defaultModel, provider: defaultProvider};
        }

        return null;
    }, [agentDefaultModel, agentDefaultProvider, defaultModel, defaultProvider, selectedModel, selectedProvider]);

    const reasoningEffortChoices = useMemo(() => {
        if (onReasoningEffortChange == null || effectiveSelection == null) {
            return [];
        }

        return getReasoningEffortChoices(
            providers.find((candidate) => candidate.key === effectiveSelection.provider),
            effectiveSelection.model
        );
    }, [effectiveSelection, onReasoningEffortChange, providers]);

    const shownReasoningEffort =
        selectedReasoningEffort != null && reasoningEffortChoices.includes(selectedReasoningEffort)
            ? selectedReasoningEffort
            : null;

    const closeMenu = () => {
        setOpen(false);
        setSearchQuery('');
        setModelByIdProvider(null);
        setModelByIdValue('');
    };

    const resetUnsupportedReasoningEffort = (
        providerKey: string | null | undefined,
        modelName: string | null | undefined
    ) => {
        if (selectedReasoningEffort == null || !providerKey) {
            return;
        }

        const provider = providers.find((candidate) => candidate.key === providerKey);

        if (provider != null && !supportsReasoningEffort(provider, modelName, selectedReasoningEffort)) {
            onReasoningEffortChange?.(null);
        }
    };

    const handleSelectModel = (providerKey: string, modelName: string) => {
        onChange(providerKey, modelName);
        resetUnsupportedReasoningEffort(providerKey, modelName);
        closeMenu();
    };

    const handleSelectDefault = () => {
        onChange(null, null);
        resetUnsupportedReasoningEffort(
            agentDefaultProvider || defaultProvider,
            agentDefaultProvider ? agentDefaultModel : defaultModel
        );
        closeMenu();
    };

    const handleSelectReasoningEffort = (reasoningEffort: ReasoningEffort | null) => {
        onReasoningEffortChange?.(reasoningEffort);
        closeMenu();
    };

    const handleConfigureCredentials = () => {
        void navigate(AI_PROVIDERS_SETTINGS_PATH);
        closeMenu();
    };

    const handleSelectPersonalAgent = (agentId: number) => {
        onSelectPersonalAgent?.(agentId);
        closeMenu();
    };

    const handleSelectWorkflowChat = (chat: ModelPickerWorkflowChatI) => {
        onSelectWorkflowChat?.(chat.workflowExecutionId, chat.label);
        closeMenu();
    };

    const handleModelByIdSubmit = (providerKey: string) => {
        const trimmed = modelByIdValue.trim();

        if (trimmed.length > 0) {
            handleSelectModel(providerKey, trimmed);
        }
    };

    const triggerClassName = twMerge(
        'inline-flex items-center gap-1.5 rounded-md text-sm font-medium text-foreground transition-colors hover:text-accent-foreground focus-visible:ring-1 focus-visible:ring-ring focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-50',
        layout === 'compact'
            ? 'h-7 border border-transparent bg-transparent px-2 hover:border-input hover:bg-accent'
            : 'h-9 w-full justify-between border border-input bg-background px-3 hover:bg-accent',
        iconOnly && 'size-7 justify-center border-0 bg-transparent px-0'
    );

    return (
        <DropdownMenu onOpenChange={(next) => (next ? setOpen(true) : closeMenu())} open={open}>
            <DropdownMenuTrigger asChild>
                <button
                    aria-label="Select LLM provider and model"
                    className={triggerClassName}
                    title={iconOnly ? triggerContent.label : undefined}
                    type="button"
                >
                    {triggerContent.icon ? (
                        <InlineSVG className="size-4 shrink-0" src={triggerContent.icon} />
                    ) : (
                        <BrainCircuitIcon className="size-4 shrink-0 text-muted-foreground" />
                    )}

                    {!iconOnly && <span className="truncate">{triggerContent.label}</span>}

                    {!iconOnly && layout === 'full' && (
                        <ChevronDownIcon className="size-4 shrink-0 text-muted-foreground" />
                    )}
                </button>
            </DropdownMenuTrigger>

            <DropdownMenuContent align="start" className="w-72">
                <div className="px-2 py-1.5">
                    <input
                        aria-label="Search providers"
                        className="w-full rounded-sm border border-input bg-background px-2 py-1 text-sm placeholder:text-muted-foreground focus:ring-1 focus:ring-ring focus:outline-none"
                        onChange={(event) => setSearchQuery(event.target.value)}
                        onKeyDown={(event) => event.stopPropagation()}
                        placeholder="Search providers..."
                        type="text"
                        value={searchQuery}
                    />
                </div>

                <DropdownMenuSeparator />

                {workspaceDefaultLabel != null && (
                    <>
                        <DropdownMenuItem onSelect={() => handleSelectDefault()}>
                            <BrainCircuitIcon className="text-muted-foreground" />

                            <span>
                                {agentDefaultProvider && agentDefaultModel
                                    ? 'Use agent default'
                                    : `Use ${workspaceDefaultLabel.toLowerCase()}`}
                            </span>
                        </DropdownMenuItem>

                        <DropdownMenuSeparator />
                    </>
                )}

                {showPersonalAgentsSection && (
                    <DropdownMenuSub>
                        <DropdownMenuSubTrigger>
                            <BotIcon className="text-muted-foreground" />

                            <span>Personal agents</span>
                        </DropdownMenuSubTrigger>

                        <DropdownMenuPortal>
                            <DropdownMenuSubContent className="max-h-80 overflow-y-auto">
                                {sortedPersonalAgents.length === 0 ? (
                                    <div className="px-2 py-1.5 text-sm text-muted-foreground">No matching agents.</div>
                                ) : (
                                    sortedPersonalAgents.map((agent) => (
                                        <DropdownMenuItem
                                            key={agent.id}
                                            onSelect={() => handleSelectPersonalAgent(agent.id)}
                                        >
                                            <span className="truncate">{agent.title || agent.name}</span>
                                        </DropdownMenuItem>
                                    ))
                                )}
                            </DropdownMenuSubContent>
                        </DropdownMenuPortal>
                    </DropdownMenuSub>
                )}

                {showWorkflowChatsSection && (
                    <DropdownMenuSub>
                        <DropdownMenuSubTrigger>
                            <WorkflowIcon className="text-muted-foreground" />

                            <span>Workflow chats</span>
                        </DropdownMenuSubTrigger>

                        <DropdownMenuPortal>
                            <DropdownMenuSubContent className="max-h-80 overflow-y-auto">
                                {sortedWorkflowChats.length === 0 ? (
                                    <div className="px-2 py-1.5 text-sm text-muted-foreground">
                                        No matching workflows.
                                    </div>
                                ) : (
                                    sortedWorkflowChats.map((chat) => (
                                        <DropdownMenuItem
                                            key={chat.workflowExecutionId}
                                            onSelect={() => handleSelectWorkflowChat(chat)}
                                        >
                                            <span className="truncate">{chat.label}</span>
                                        </DropdownMenuItem>
                                    ))
                                )}
                            </DropdownMenuSubContent>
                        </DropdownMenuPortal>
                    </DropdownMenuSub>
                )}

                {(showPersonalAgentsSection || showWorkflowChatsSection) && <DropdownMenuSeparator />}

                {sortedProviders.length === 0 ? (
                    <div className="px-2 py-1.5 text-sm text-muted-foreground">
                        {searchQuery.trim() ? 'No matching providers.' : 'No providers available.'}
                    </div>
                ) : (
                    sortedProviders.map((provider) => (
                        <DropdownMenuSub key={provider.key}>
                            <DropdownMenuSubTrigger>
                                {provider.icon ? (
                                    <InlineSVG className="size-4 shrink-0" src={provider.icon} />
                                ) : (
                                    <BrainCircuitIcon className="size-4 shrink-0 text-muted-foreground" />
                                )}

                                <span className="truncate">{provider.name}</span>
                            </DropdownMenuSubTrigger>

                            <DropdownMenuPortal>
                                <DropdownMenuSubContent className="max-h-80 overflow-y-auto">
                                    {!provider.enabled ? (
                                        <DropdownMenuItem onSelect={handleConfigureCredentials}>
                                            <SettingsIcon className="text-muted-foreground" />

                                            <span>Configure credentials</span>
                                        </DropdownMenuItem>
                                    ) : (
                                        <>
                                            {provider.models.length === 0 && (
                                                <div className="px-2 py-1.5 text-sm text-muted-foreground">
                                                    No chat models installed
                                                </div>
                                            )}

                                            {provider.models.map((model) => (
                                                <DropdownMenuItem
                                                    key={model.name}
                                                    onSelect={() => handleSelectModel(provider.key, model.name)}
                                                >
                                                    <span className="truncate">{model.label || model.name}</span>
                                                </DropdownMenuItem>
                                            ))}

                                            {provider.supportsModelById && (
                                                <>
                                                    <DropdownMenuSeparator />

                                                    {modelByIdProvider === provider.key ? (
                                                        <div className="px-2 py-1.5">
                                                            <input
                                                                aria-label="Model id"
                                                                autoFocus
                                                                className="w-full rounded-sm border border-input bg-background px-2 py-1 text-sm focus:ring-1 focus:ring-ring focus:outline-none"
                                                                onChange={(event) =>
                                                                    setModelByIdValue(event.target.value)
                                                                }
                                                                onKeyDown={(event) => {
                                                                    event.stopPropagation();

                                                                    if (event.key === 'Enter') {
                                                                        handleModelByIdSubmit(provider.key);
                                                                    }
                                                                }}
                                                                placeholder="model-id"
                                                                type="text"
                                                                value={modelByIdValue}
                                                            />
                                                        </div>
                                                    ) : (
                                                        <DropdownMenuItem
                                                            onSelect={(event) => {
                                                                event.preventDefault();
                                                                setModelByIdProvider(provider.key);
                                                                setModelByIdValue('');
                                                            }}
                                                        >
                                                            <PlusIcon className="text-muted-foreground" />

                                                            <span>Choose model by ID</span>
                                                        </DropdownMenuItem>
                                                    )}
                                                </>
                                            )}
                                        </>
                                    )}
                                </DropdownMenuSubContent>
                            </DropdownMenuPortal>
                        </DropdownMenuSub>
                    ))
                )}

                {reasoningEffortChoices.length > 0 && (
                    <>
                        <DropdownMenuSeparator />

                        <DropdownMenuSub>
                            <DropdownMenuSubTrigger
                                aria-label={`Effort, ${getReasoningEffortLabel(shownReasoningEffort)}`}
                            >
                                <GaugeIcon className="text-muted-foreground" />

                                <span>Effort</span>

                                <span className="ml-auto pl-2 text-xs text-muted-foreground">
                                    {getReasoningEffortLabel(shownReasoningEffort)}
                                </span>
                            </DropdownMenuSubTrigger>

                            <DropdownMenuPortal>
                                <DropdownMenuSubContent className="w-64">
                                    <p className="px-2 py-1.5 text-xs text-muted-foreground">
                                        Higher effort means more thorough responses, but takes longer and costs more.
                                    </p>

                                    <DropdownMenuSeparator />

                                    {[null, ...reasoningEffortChoices].map((reasoningEffort) => (
                                        <DropdownMenuItem
                                            aria-label={getReasoningEffortAriaLabel(reasoningEffort)}
                                            key={reasoningEffort ?? 'DEFAULT'}
                                            onSelect={() => handleSelectReasoningEffort(reasoningEffort)}
                                        >
                                            <CheckIcon
                                                className={twMerge(
                                                    reasoningEffort !== shownReasoningEffort && 'invisible'
                                                )}
                                            />

                                            <span className="flex items-center">
                                                {getReasoningEffortLabel(reasoningEffort)}

                                                {reasoningEffort === ReasoningEffort.Medium && (
                                                    <span className="ml-2 rounded-sm bg-muted px-1 text-xs text-muted-foreground">
                                                        Recommended
                                                    </span>
                                                )}

                                                {reasoningEffort === ReasoningEffort.Max && (
                                                    <span className="ml-2 flex items-center gap-1 rounded-sm bg-amber-500/15 px-1 text-xs text-amber-500">
                                                        <TriangleAlertIcon className="size-3" />

                                                        {MAX_REASONING_EFFORT_WARNING}
                                                    </span>
                                                )}
                                            </span>
                                        </DropdownMenuItem>
                                    ))}
                                </DropdownMenuSubContent>
                            </DropdownMenuPortal>
                        </DropdownMenuSub>
                    </>
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

export default ModelPicker;
