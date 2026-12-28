import {MultiSelectOptionType} from '@/components/MultiSelect/MultiSelect';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {
    McpComponent,
    McpServer,
    useCustomRolesQuery,
    useMcpComponentRequiredRolesQuery,
    useUpdateMcpComponentRequiredRolesMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useMemo, useState} from 'react';

import {
    BUILT_IN_ROLES,
    getBuiltInRoleLabel,
    getCustomRoleValue,
    getRequiredRoleLabel,
    getRequiredRoleValue,
    toRequiredRoleInput,
} from '../utils/mcpRequiredRoles';

const MCP_VIEW_SCOPE = 'MCP_VIEW';

interface UseMcpComponentRolesDialogProps {
    mcpComponent: McpComponent;
    mcpServer: McpServer;
    onOpenChange: (open: boolean) => void;
}

const useMcpComponentRolesDialog = ({mcpComponent, mcpServer, onOpenChange}: UseMcpComponentRolesDialogProps) => {
    const [changedValues, setChangedValues] = useState<string[] | undefined>();

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canManageMembers = useHasWorkspaceScope(
        currentWorkspaceId,
        'WORKSPACE_MEMBER_MANAGE',
        +mcpServer.environmentId
    );

    const {
        data: requiredRolesData,
        isError: requiredRolesError,
        isLoading: requiredRolesLoading,
    } = useMcpComponentRequiredRolesQuery({mcpServerId: mcpServer.id});

    const {
        data: customRolesData,
        isError: customRolesError,
        isLoading: customRolesLoading,
    } = useCustomRolesQuery({workspaceId: currentWorkspaceId?.toString()}, {enabled: canManageMembers});

    const queryClient = useQueryClient();

    const updateRequiredRolesMutation = useUpdateMcpComponentRequiredRolesMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['mcpComponentRequiredRoles']});

            onOpenChange(false);
        },
    });

    const requiredRoles = useMemo(
        () =>
            requiredRolesData?.mcpComponentRequiredRoles?.find(
                ({mcpComponentId}) => mcpComponentId.toString() === mcpComponent.id.toString()
            )?.roles || [],
        [mcpComponent.id, requiredRolesData]
    );

    const options = useMemo<MultiSelectOptionType[]>(() => {
        const customRoleOptions = (customRolesData?.customRoles || [])
            .filter((customRole) => customRole != null)
            .map((customRole) => {
                const connectable = customRole.scopes.includes(MCP_VIEW_SCOPE);

                return {
                    description: connectable ? undefined : 'Cannot connect to MCP servers',
                    disabled: !connectable,
                    label: customRole.name,
                    value: getCustomRoleValue(customRole.id),
                };
            })
            .sort((option, otherOption) => option.label.localeCompare(otherOption.label));

        return [
            ...BUILT_IN_ROLES.map((builtInRole) => ({label: getBuiltInRoleLabel(builtInRole), value: builtInRole})),
            ...customRoleOptions,
        ];
    }, [customRolesData]);

    const selectedValues = changedValues || requiredRoles.map(getRequiredRoleValue);

    const handleSave = () =>
        updateRequiredRolesMutation.mutate({
            mcpComponentId: mcpComponent.id,
            roles: selectedValues.map(toRequiredRoleInput),
        });

    return {
        canManageMembers,
        handleSave,
        isError: requiredRolesError || customRolesError,
        isLoading: requiredRolesLoading || customRolesLoading,
        isSaveDisabled: !requiredRolesData || !customRolesData || updateRequiredRolesMutation.isPending,
        options,
        roleLabels: requiredRoles.map(getRequiredRoleLabel),
        selectedValues,
        setSelectedValues: setChangedValues,
    };
};

export default useMcpComponentRolesDialog;
