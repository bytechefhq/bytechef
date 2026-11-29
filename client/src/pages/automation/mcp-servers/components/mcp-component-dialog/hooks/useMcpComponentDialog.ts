import useMcpComponentToolForms from '@/pages/platform/mcp-servers/hooks/useMcpComponentToolForms';
import useCeEdition from '@/shared/edition/useCeEdition';
import {Connection} from '@/shared/middleware/automation/configuration';
import {
    McpComponent,
    useAuthoritiesQuery,
    useCreateMcpComponentWithToolsMutation,
    useMcpToolsByComponentIdQuery,
    useUpdateMcpComponentWithToolsMutation,
} from '@/shared/middleware/graphql';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {getRoleLabel} from '@/shared/util/role-utils';
import {useQueryClient} from '@tanstack/react-query';
import {useMemo, useState} from 'react';

import {SelectedToolType} from './useMcpComponentDialogToolSelectionStep';

export type StepType = 'components' | 'servers' | 'tools';

interface UseMcpComponentDialogProps {
    mcpComponent?: McpComponent;
    mcpServerId: string;
    mode?: 'components' | 'servers';
    open?: boolean;
    onOpenChange?: (open: boolean) => void;
}

const useMcpComponentDialog = ({
    mcpComponent,
    mcpServerId,
    mode = 'components',
    onOpenChange,
    open,
}: UseMcpComponentDialogProps) => {
    const initialStep: StepType = mcpComponent ? 'tools' : mode;

    const [catalogEntrySlug, setCatalogEntrySlug] = useState<string | null>(null);
    const [currentStep, setCurrentStep] = useState<StepType>(initialStep);
    const [selectedComponent, setSelectedComponent] = useState<ComponentDefinitionBasic | null>(
        mcpComponent
            ? ({
                  name: mcpComponent.componentName,
                  title: mcpComponent.title || mcpComponent.componentName,
                  version: mcpComponent.componentVersion,
              } as ComponentDefinitionBasic)
            : null
    );
    const [selectedTools, setSelectedTools] = useState<SelectedToolType[]>([]);
    const [selectedConnection, setSelectedConnection] = useState<Connection | null>(null);
    const [requiredAuthorities, setRequiredAuthorities] = useState<string[]>(mcpComponent?.requiredAuthorities ?? []);

    const ceEdition = useCeEdition();

    const {data: authoritiesData, isLoading: authoritiesLoading} = useAuthoritiesQuery({}, {enabled: !ceEdition});

    const {data: existingTools} = useMcpToolsByComponentIdQuery(
        {
            mcpComponentId: mcpComponent?.id?.toString() || '',
        },
        {
            enabled: !!mcpComponent?.id && open,
        }
    );

    const {data: componentDefinition} = useGetComponentDefinitionQuery(
        {
            componentName: selectedComponent?.name || '',
            componentVersion: selectedComponent?.version || 1,
        },
        !!selectedComponent
    );

    const queryClient = useQueryClient();

    const {aiValuesByTool, buildToolsPayload, isAwaitingSeeding, registerToolForm, savedParametersByToolName} =
        useMcpComponentToolForms({
            componentName: selectedComponent?.name || '',
            componentVersion: selectedComponent?.version ?? 1,
            existingTools: existingTools?.mcpToolsByComponentId,
            selectedTools,
        });

    const invalidateMcpQueries = () => {
        void queryClient.invalidateQueries({queryKey: ['mcpComponentsByServerId']});
        void queryClient.invalidateQueries({queryKey: ['mcpToolsByComponentId']});
        void queryClient.invalidateQueries({queryKey: ['workspaceMcpServers']});
    };

    const createMcpComponentWithToolsMutation = useCreateMcpComponentWithToolsMutation({
        onSuccess: invalidateMcpQueries,
    });

    const updateMcpComponentWithToolsMutation = useUpdateMcpComponentWithToolsMutation({
        onSuccess: invalidateMcpQueries,
    });

    const authorityOptions = useMemo(() => {
        const authorities = new Set([...(authoritiesData?.authorities ?? []), ...requiredAuthorities]);

        return Array.from(authorities)
            .map((authority) => ({label: getRoleLabel(authority), value: authority}))
            .sort((option, otherOption) => option.label.localeCompare(otherOption.label));
    }, [authoritiesData, requiredAuthorities]);

    const handleComponentSelect = (component: ComponentDefinitionBasic) => {
        setCatalogEntrySlug(null);
        setSelectedComponent(component);
        setSelectedTools([]);
        setSelectedConnection(null);
        setCurrentStep('tools');
    };

    const handleMcpServerSelect = (
        mcpClientComponent: ComponentDefinitionBasic,
        slug: string | null,
        title: string
    ) => {
        setCatalogEntrySlug(slug);
        setSelectedComponent({...mcpClientComponent, title});
        setSelectedTools([]);
        setSelectedConnection(null);
        setCurrentStep('tools');
    };

    const handleClose = () => {
        if (onOpenChange) {
            onOpenChange(false);
        }

        setCurrentStep(initialStep);
        setSelectedComponent(
            mcpComponent
                ? ({
                      name: mcpComponent.componentName,
                      title: mcpComponent.title || mcpComponent.componentName,
                      version: mcpComponent.componentVersion,
                  } as ComponentDefinitionBasic)
                : null
        );
        setRequiredAuthorities(mcpComponent?.requiredAuthorities ?? []);

        if (!mcpComponent) {
            setCatalogEntrySlug(null);
            setSelectedTools([]);
            setSelectedConnection(null);
        }
    };

    const handleSave = async () => {
        if (!selectedComponent) {
            return;
        }

        const tools = await buildToolsPayload(selectedTools);

        const onMutationSuccess = () => {
            if (onOpenChange) {
                onOpenChange(false);
            }

            setCurrentStep(initialStep);

            if (!mcpComponent) {
                setCatalogEntrySlug(null);
                setSelectedComponent(null);
            }

            setSelectedTools([]);
            setSelectedConnection(null);
            setRequiredAuthorities(mcpComponent?.requiredAuthorities ?? []);
        };

        if (mcpComponent?.id) {
            updateMcpComponentWithToolsMutation.mutate(
                {
                    id: mcpComponent.id.toString(),
                    input: {
                        componentName: selectedComponent.name,
                        componentVersion: selectedComponent.version,
                        connectionId: selectedConnection?.id?.toString() || undefined,
                        mcpServerId,
                        requiredAuthorities,
                        tools,
                        version: mcpComponent.version,
                    },
                },
                {onSuccess: onMutationSuccess}
            );
        } else {
            createMcpComponentWithToolsMutation.mutate(
                {
                    input: {
                        componentName: selectedComponent.name,
                        componentVersion: selectedComponent.version,
                        connectionId: selectedConnection?.id?.toString() || undefined,
                        mcpServerId,
                        requiredAuthorities,
                        tools,
                    },
                },
                {onSuccess: onMutationSuccess}
            );
        }
    };

    const handleBack = () => {
        if (mcpComponent) {
            handleClose();

            return;
        }

        setCatalogEntrySlug(null);
        setCurrentStep(initialStep);
        setSelectedComponent(null);
        setSelectedTools([]);
        setSelectedConnection(null);
    };

    const handleOpenChange = (newOpen: boolean) => {
        if (onOpenChange) {
            onOpenChange(newOpen);
        }

        if (newOpen) {
            return;
        }

        setCurrentStep(initialStep);

        setSelectedComponent(
            mcpComponent
                ? ({
                      name: mcpComponent.componentName,
                      title: mcpComponent.title || mcpComponent.componentName,
                      version: mcpComponent.componentVersion,
                  } as ComponentDefinitionBasic)
                : null
        );
        setRequiredAuthorities(mcpComponent?.requiredAuthorities ?? []);

        if (!mcpComponent) {
            setCatalogEntrySlug(null);
            setSelectedTools([]);
            setSelectedConnection(null);
        }
    };

    const connectionRequired = !!componentDefinition?.connection && componentDefinition.connectionRequired;

    const isConnectionMissing = connectionRequired && !selectedConnection;

    const isSavePending =
        isAwaitingSeeding ||
        createMcpComponentWithToolsMutation.isPending ||
        updateMcpComponentWithToolsMutation.isPending;

    return {
        aiValuesByTool,
        authoritiesLoading,
        authorityOptions,
        catalogEntrySlug,
        connectionRequired,
        currentStep,
        existingTools,
        handleBack,
        handleClose,
        handleComponentSelect,
        handleMcpServerSelect,
        handleOpenChange,
        handleSave,
        isConnectionMissing,
        isSavePending,
        registerToolForm,
        requiredAuthorities,
        savedParametersByToolName,
        selectedComponent,
        selectedConnection,
        selectedTools,
        setRequiredAuthorities,
        setSelectedConnection,
        setSelectedTools,
    };
};

export default useMcpComponentDialog;
