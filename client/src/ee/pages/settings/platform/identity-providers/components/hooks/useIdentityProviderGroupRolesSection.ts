import {CUSTOM_ROLE_PREFIX} from '@/ee/pages/settings/automation/users/util/workspace-role-values';
import {useGetWorkspacesQuery} from '@/ee/shared/queries/automation/workspaces.queries';
import {
    ScimGroupWorkspaceRoleInput,
    ScimGroupWorkspaceRolesQuery,
    WorkspaceRole,
    useCustomRolesQuery,
    useSaveScimGroupWorkspaceRolesMutation,
    useScimGroupWorkspaceRolesQuery,
    useScimGroupsQuery,
} from '@/shared/middleware/graphql';
import {getRoleLabel} from '@/shared/util/role-utils';
import {useQueryClient} from '@tanstack/react-query';
import {useMemo, useRef, useState} from 'react';

export interface GroupRoleLinkI {
    key: string;
    roleValue: string;
    scimGroupId: string;
    workspaceId: string;
}

interface OptionI {
    label: string;
    value: string;
}

type LinkFieldType = 'roleValue' | 'scimGroupId' | 'workspaceId';

interface UseIdentityProviderGroupRolesSectionI {
    error: string | null;
    groupOptions: OptionI[];
    handleAddClick: () => void;
    handleLinkChange: (key: string, field: LinkFieldType, value: string) => void;
    handleMoveClick: (index: number, offset: -1 | 1) => void;
    handleRemoveClick: (key: string) => void;
    handleSaveClick: () => void;
    hasDuplicates: boolean;
    isLoadError: boolean;
    isLoading: boolean;
    links: GroupRoleLinkI[];
    roleOptions: OptionI[];
    saveDisabled: boolean;
    workspaceOptions: OptionI[];
}

const toLinks = (data: ScimGroupWorkspaceRolesQuery | undefined): GroupRoleLinkI[] =>
    (data?.scimGroupWorkspaceRoles ?? []).map(({customRoleId, id, scimGroupId, workspaceId, workspaceRole}) => ({
        key: id,
        roleValue: customRoleId ? `${CUSTOM_ROLE_PREFIX}${customRoleId}` : (workspaceRole ?? ''),
        scimGroupId,
        workspaceId,
    }));

const toInput = ({roleValue, scimGroupId, workspaceId}: GroupRoleLinkI): ScimGroupWorkspaceRoleInput =>
    roleValue.startsWith(CUSTOM_ROLE_PREFIX)
        ? {customRoleId: roleValue.slice(CUSTOM_ROLE_PREFIX.length), scimGroupId, workspaceId}
        : {scimGroupId, workspaceId, workspaceRole: roleValue as WorkspaceRole};

export default function useIdentityProviderGroupRolesSection(
    identityProviderId: string
): UseIdentityProviderGroupRolesSectionI {
    const [changedLinks, setChangedLinks] = useState<GroupRoleLinkI[] | null>(null);
    const [error, setError] = useState<string | null>(null);

    const newLinkCountRef = useRef(0);

    const queryClient = useQueryClient();

    const customRolesQuery = useCustomRolesQuery({});
    const linksQuery = useScimGroupWorkspaceRolesQuery({identityProviderId});
    const scimGroupsQuery = useScimGroupsQuery({identityProviderId});
    const workspacesQuery = useGetWorkspacesQuery();

    const queries = [customRolesQuery, linksQuery, scimGroupsQuery, workspacesQuery];

    const saveMutation = useSaveScimGroupWorkspaceRolesMutation<Error>({
        onError: (mutationError) => setError(mutationError.message),
        onSuccess: ({saveScimGroupWorkspaceRoles}) => {
            queryClient.setQueryData<ScimGroupWorkspaceRolesQuery>(['ScimGroupWorkspaceRoles', {identityProviderId}], {
                scimGroupWorkspaceRoles: saveScimGroupWorkspaceRoles,
            });
            void queryClient.invalidateQueries({queryKey: ['WorkspaceUsers']});

            setChangedLinks(null);
        },
    });

    const savedLinks = useMemo(() => toLinks(linksQuery.data), [linksQuery.data]);

    const links = changedLinks ?? savedLinks;

    const linkIdentities = links
        .filter(({scimGroupId, workspaceId}) => scimGroupId && workspaceId)
        .map(({scimGroupId, workspaceId}) => `${scimGroupId}:${workspaceId}`);

    const hasDuplicates = new Set(linkIdentities).size < linkIdentities.length;
    const isComplete = links.every(({roleValue, scimGroupId, workspaceId}) => roleValue && scimGroupId && workspaceId);

    const changeLinks = (newLinks: GroupRoleLinkI[]) => {
        setError(null);
        setChangedLinks(newLinks);
    };

    const handleAddClick = () => {
        newLinkCountRef.current += 1;

        changeLinks([
            ...links,
            {key: `new-${newLinkCountRef.current}`, roleValue: '', scimGroupId: '', workspaceId: ''},
        ]);
    };

    const handleMoveClick = (index: number, offset: -1 | 1) => {
        const newLinks = [...links];

        [newLinks[index], newLinks[index + offset]] = [newLinks[index + offset], newLinks[index]];

        changeLinks(newLinks);
    };

    const handleSaveClick = () => {
        setError(null);

        saveMutation.mutate({identityProviderId, links: links.map(toInput)});
    };

    return {
        error,
        groupOptions: (scimGroupsQuery.data?.scimGroups ?? []).map(({displayName, id, memberCount}) => ({
            label: `${displayName} (${memberCount} ${memberCount === 1 ? 'member' : 'members'})`,
            value: id,
        })),
        handleAddClick,
        handleLinkChange: (key, field, value) =>
            changeLinks(links.map((link) => (link.key === key ? {...link, [field]: value} : link))),
        handleMoveClick,
        handleRemoveClick: (key) => changeLinks(links.filter((link) => link.key !== key)),
        handleSaveClick,
        hasDuplicates,
        isLoadError: queries.some((query) => query.isError),
        isLoading: queries.some((query) => query.isLoading),
        links,
        roleOptions: [
            ...Object.values(WorkspaceRole).map((workspaceRole) => ({
                label: getRoleLabel(workspaceRole),
                value: workspaceRole as string,
            })),
            ...(customRolesQuery.data?.customRoles ?? []).map(({id, name}) => ({
                label: name,
                value: `${CUSTOM_ROLE_PREFIX}${id}`,
            })),
        ],
        saveDisabled: !changedLinks || !isComplete || hasDuplicates || saveMutation.isPending,
        workspaceOptions: (workspacesQuery.data ?? []).map(({id, name}) => ({label: name, value: String(id)})),
    };
}
