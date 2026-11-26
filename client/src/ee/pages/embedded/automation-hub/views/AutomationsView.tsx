import LoadingDots from '@/components/LoadingDots';
import {Alert, AlertDescription, AlertTitle} from '@/components/ui/alert';
import {
    useCreateBlankAutomationMutation,
    useDeleteAutomationMutation,
    useDeprovisionReferenceMutation,
    useSetAutomationEnabledMutation,
    useSetAutomationMcpEnabledMutation,
} from '@/ee/pages/embedded/automation-hub/mutations/automationHub.mutations';
import {
    AutomationHubKeys,
    useGetAutomationsQuery,
    useGetTemplateProjectsQuery,
} from '@/ee/pages/embedded/automation-hub/queries/automationHub.queries';
import {useAutomationHubStore} from '@/ee/pages/embedded/automation-hub/stores/useAutomationHubStore';
import CatalogToolbar, {
    CATALOG_LAYOUT_STORAGE_KEY,
} from '@/ee/pages/embedded/automation-hub/views/components/CatalogToolbar';
import CreateAutomationWithAiDialog from '@/ee/pages/embedded/automation-hub/views/components/CreateAutomationWithAiDialog';
import TemplateGridSection, {
    CatalogFilterType,
    CatalogLayoutType,
} from '@/ee/pages/embedded/automation-hub/views/components/TemplateGridSection';
import {getEmbedCredentials} from '@/ee/pages/embedded/shared/embedCredentials';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {ActivationDialog} from '@bytechef/embedded';
import {AutomationProjectWorkflowTemplate, ConnectedUserProjectWorkflow} from '@bytechef/embedded-api';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useMemo, useState} from 'react';
import {useNavigate} from 'react-router-dom';
import {useShallow} from 'zustand/react/shallow';

const readStoredLayout = (): string | undefined => {
    try {
        return localStorage.getItem(CATALOG_LAYOUT_STORAGE_KEY) ?? undefined;
    } catch {
        return undefined;
    }
};

const isNewer = (automation: ConnectedUserProjectWorkflow, other: ConnectedUserProjectWorkflow): boolean =>
    !!automation.createdDate && !!other.createdDate && automation.createdDate > other.createdDate;

interface AutomationsViewProps {
    onActivate?: (template: AutomationProjectWorkflowTemplate) => void;
}

const AutomationsView = ({onActivate}: AutomationsViewProps) => {
    const [activeTemplate, setActiveTemplate] = useState<AutomationProjectWorkflowTemplate>();
    const [storedLayout, setStoredLayout] = useState<CatalogLayoutType | undefined>(
        () => readStoredLayout() as CatalogLayoutType | undefined
    );

    const [createWithAiDialogOpen, setCreateWithAiDialogOpen] = useState(false);
    const [filter, setFilter] = useState<CatalogFilterType>('all');
    const [search, setSearch] = useState('');

    const {
        connectionDialogAllowed,
        defaultLayout,
        editWorkflowAllowed,
        layoutSwitcherAllowed,
        newWorkflowEnabled,
        themeMode,
    } = useAutomationHubStore(
        useShallow((state) => ({
            connectionDialogAllowed: state.connectionDialogAllowed,
            defaultLayout: state.defaultLayout,
            editWorkflowAllowed: state.editWorkflowAllowed,
            layoutSwitcherAllowed: state.layoutSwitcherAllowed,
            newWorkflowEnabled: state.tabs.newWorkflow,
            themeMode: state.theme.mode,
        }))
    );

    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const navigate = useNavigate();
    const queryClient = useQueryClient();

    const {data: projects, error: projectsError, isLoading: projectsLoading} = useGetTemplateProjectsQuery();
    const {data: automations, error: automationsError, isLoading: automationsLoading} = useGetAutomationsQuery();

    const {isPending: createBlankAutomationPending, mutate: createBlankAutomation} = useCreateBlankAutomationMutation();
    const {mutateAsync: deleteAutomation} = useDeleteAutomationMutation();
    const {mutateAsync: deprovisionReference} = useDeprovisionReferenceMutation();
    const {mutateAsync: setEnabled} = useSetAutomationEnabledMutation();
    const {mutateAsync: setMcpEnabled} = useSetAutomationMcpEnabledMutation();

    const handleActivated = useCallback(() => {
        void queryClient.invalidateQueries({queryKey: AutomationHubKeys.automations});
        void queryClient.invalidateQueries({queryKey: AutomationHubKeys.connections});
        void queryClient.invalidateQueries({queryKey: AutomationHubKeys.integrations});
    }, [queryClient]);

    const handleEditWorkflow = useCallback(
        (workflowUuid: string) => void navigate(`/embedded/hub/builder/${workflowUuid}`),
        [navigate]
    );

    const {automationsByTemplateId, templateCopies, unmatchedAutomations} = useMemo(() => {
        const publishedTemplates = (projects || []).flatMap((project) => project.workflowTemplates || []);

        const publishedTemplateIds = new Set(publishedTemplates.map((template) => template.id));
        const multipleCopiesTemplateIds = new Set(
            publishedTemplates.filter((template) => template.multipleCopiesAllowed).map((template) => template.id)
        );

        const copies: ConnectedUserProjectWorkflow[] = [];
        const matchedAutomations = new Map<string, ConnectedUserProjectWorkflow>();
        const unmatched: ConnectedUserProjectWorkflow[] = [];

        for (const automation of automations || []) {
            const templateId =
                automation.kind === 'REFERENCE' ? automation.automationUuid : automation.copiedFromWorkflowUuid;

            if (!templateId || automation.dangling || !publishedTemplateIds.has(templateId)) {
                unmatched.push(automation);

                continue;
            }

            if (automation.kind !== 'REFERENCE' && multipleCopiesTemplateIds.has(templateId)) {
                copies.push(automation);

                continue;
            }

            const matchedAutomation = matchedAutomations.get(templateId);

            if (!matchedAutomation) {
                matchedAutomations.set(templateId, automation);
            } else if (automation.kind === 'REFERENCE' || matchedAutomation.kind === 'REFERENCE') {
                unmatched.push(automation);
            } else if (isNewer(automation, matchedAutomation)) {
                matchedAutomations.set(templateId, automation);

                copies.push(matchedAutomation);
            } else {
                copies.push(automation);
            }
        }

        return {automationsByTemplateId: matchedAutomations, templateCopies: copies, unmatchedAutomations: unmatched};
    }, [automations, projects]);

    const layout = layoutSwitcherAllowed ? (storedLayout ?? defaultLayout) : defaultLayout;

    const handleLayoutChange = (nextLayout: CatalogLayoutType) => {
        setStoredLayout(nextLayout);

        try {
            localStorage.setItem(CATALOG_LAYOUT_STORAGE_KEY, nextLayout);
        } catch {
            return;
        }
    };

    const handleCreateBlankAutomation = () => {
        createBlankAutomation(undefined, {
            onSuccess: (workflowUuid) => navigate(`/embedded/hub/builder/${workflowUuid}`),
        });
    };

    const handleCreateWithAi = (prompt: string) => {
        createBlankAutomation(undefined, {
            onSuccess: (workflowUuid) => {
                const {
                    bindWorkflowEditorWorkflow,
                    generateConversationId,
                    resetMessages,
                    setContext,
                    setPendingPrompt,
                } = useCopilotStore.getState();

                bindWorkflowEditorWorkflow(`connectedUser:${workflowUuid}`);
                resetMessages();
                generateConversationId();
                setContext({mode: MODE.BUILD, parameters: {workflowUuid}, source: Source.WORKFLOW_BUILDER_EMBEDDED});
                setPendingPrompt(prompt);

                useCopilotPanelStore.getState().setCopilotPanelOpen(true);

                setCreateWithAiDialogOpen(false);

                void navigate(`/embedded/hub/builder/${workflowUuid}`);
            },
        });
    };

    const handleUseTemplate = (template: AutomationProjectWorkflowTemplate) => {
        if (onActivate) {
            onActivate(template);

            return;
        }

        setActiveTemplate(template);
    };

    if (projectsLoading || automationsLoading) {
        return (
            <div className="flex size-full items-center justify-center" data-testid="automations-view-loading">
                <LoadingDots />
            </div>
        );
    }

    return (
        <div className="flex size-full flex-col gap-6 overflow-y-auto">
            <CatalogToolbar
                filter={filter}
                layout={layout}
                layoutSwitcherAllowed={layoutSwitcherAllowed}
                newWorkflowEnabled={newWorkflowEnabled}
                onCreateBlankAutomation={handleCreateBlankAutomation}
                onCreateWithAi={copilotEnabled ? () => setCreateWithAiDialogOpen(true) : undefined}
                onFilterChange={setFilter}
                onLayoutChange={handleLayoutChange}
                onSearchChange={setSearch}
                search={search}
            />

            {automationsError && (
                <Alert variant="destructive">
                    <AlertTitle>Unable to load automations</AlertTitle>

                    <AlertDescription>{automationsError.message}</AlertDescription>
                </Alert>
            )}

            {projectsError ? (
                <Alert variant="destructive">
                    <AlertTitle>Unable to load templates</AlertTitle>

                    <AlertDescription>{projectsError.message}</AlertDescription>
                </Alert>
            ) : (
                <TemplateGridSection
                    activationDisabled={!!automationsError}
                    automationsByTemplateId={automationsByTemplateId}
                    filter={filter}
                    layout={layout}
                    newWorkflowEnabled={newWorkflowEnabled}
                    onDeleteAutomation={deleteAutomation}
                    onDeprovisionReference={deprovisionReference}
                    onSetEnabled={setEnabled}
                    onSetMcpEnabled={setMcpEnabled}
                    onUseTemplate={handleUseTemplate}
                    projects={projects || []}
                    search={search}
                    templateCopies={templateCopies}
                    unmatchedAutomations={unmatchedAutomations}
                />
            )}

            {createWithAiDialogOpen && (
                <CreateAutomationWithAiDialog
                    isPending={createBlankAutomationPending}
                    onClose={() => setCreateWithAiDialogOpen(false)}
                    onCreate={handleCreateWithAi}
                />
            )}

            {activeTemplate?.id && (
                <ActivationDialog
                    baseUrl={import.meta.env.VITE_API_BASE_PATH || ''}
                    connectionCreationAllowed={connectionDialogAllowed}
                    environment={getEmbedCredentials().environment || 'PRODUCTION'}
                    jwtToken={getEmbedCredentials().jwtToken || ''}
                    mode={themeMode}
                    onActivated={handleActivated}
                    onClose={() => setActiveTemplate(undefined)}
                    onEditWorkflow={editWorkflowAllowed ? handleEditWorkflow : undefined}
                    workflowTemplateId={activeTemplate.id}
                />
            )}
        </div>
    );
};

export default AutomationsView;
