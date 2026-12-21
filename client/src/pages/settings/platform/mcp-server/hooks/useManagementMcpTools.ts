import {
    ManagementMcpToolAreaId,
    ManagementMcpToolSectionId,
    type ManagementMcpToolSectionsQuery,
    useManagementMcpToolSectionsQuery,
    useUpdateManagementMcpToolAreaEnabledMutation,
    useUpdateManagementMcpToolEnabledMutation,
    useUpdateManagementMcpToolSectionEnabledMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback} from 'react';

type QuerySectionType = ManagementMcpToolSectionsQuery['managementMcpToolSections'][number];

type RefreshingType = {refreshing?: boolean};

export type ManagementMcpToolAreaType = QuerySectionType['areas'][number] & RefreshingType;

export type ManagementMcpToolSectionType = Omit<QuerySectionType, 'areas'> & {
    areas: ManagementMcpToolAreaType[];
} & RefreshingType;

export type ManagementMcpToolCategoryType = ManagementMcpToolAreaType | ManagementMcpToolSectionType;

type ManagementMcpToolType = ManagementMcpToolCategoryType['tools'][number];

const MANAGEMENT_MCP_TOOL_SECTIONS_QUERY_KEY = ['managementMcpToolSections'];

const MANAGEMENT_MCP_TOOL_SETTINGS_MUTATION_SCOPE = {id: 'managementMcpToolSettings'};

interface MutationContextI {
    previousSectionsData?: ManagementMcpToolSectionsQuery;
}

interface CategoryPatchI {
    area?: (area: ManagementMcpToolAreaType) => ManagementMcpToolAreaType;
    patchTool: (tool: ManagementMcpToolType) => ManagementMcpToolType;
    section?: (section: ManagementMcpToolSectionType) => ManagementMcpToolSectionType;
}

const keepUnchanged = <T>(value: T) => value;

const markRefreshing = <T extends RefreshingType>(category: T, enabled: boolean): T =>
    enabled ? {...category, refreshing: true} : category;

const useManagementMcpTools = () => {
    const queryClient = useQueryClient();

    const {data: sectionsData, error, isLoading} = useManagementMcpToolSectionsQuery();

    const patchCategories = useCallback(
        async ({
            area: patchArea = keepUnchanged,
            patchTool,
            section: patchSection = keepUnchanged,
        }: CategoryPatchI): Promise<MutationContextI> => {
            await queryClient.cancelQueries({queryKey: MANAGEMENT_MCP_TOOL_SECTIONS_QUERY_KEY});

            const previousSectionsData = queryClient.getQueryData<ManagementMcpToolSectionsQuery>(
                MANAGEMENT_MCP_TOOL_SECTIONS_QUERY_KEY
            );

            if (previousSectionsData) {
                queryClient.setQueryData<ManagementMcpToolSectionsQuery>(MANAGEMENT_MCP_TOOL_SECTIONS_QUERY_KEY, {
                    managementMcpToolSections: previousSectionsData.managementMcpToolSections.map((section) =>
                        patchSection({
                            ...section,
                            areas: section.areas.map((area) => patchArea({...area, tools: area.tools.map(patchTool)})),
                            tools: section.tools.map(patchTool),
                        })
                    ),
                });
            }

            return {previousSectionsData};
        },
        [queryClient]
    );

    const isLastPendingMutation = useCallback(
        () =>
            queryClient.isMutating({
                predicate: (mutation) => mutation.options.scope?.id === MANAGEMENT_MCP_TOOL_SETTINGS_MUTATION_SCOPE.id,
            }) === 1,
        [queryClient]
    );

    const restoreCategories = useCallback(
        (error: unknown, variables: unknown, context?: MutationContextI) => {
            if (context?.previousSectionsData && isLastPendingMutation()) {
                queryClient.setQueryData(MANAGEMENT_MCP_TOOL_SECTIONS_QUERY_KEY, context.previousSectionsData);
            }
        },
        [isLastPendingMutation, queryClient]
    );

    const invalidateCategories = useCallback(async () => {
        if (isLastPendingMutation()) {
            await queryClient.invalidateQueries({queryKey: MANAGEMENT_MCP_TOOL_SECTIONS_QUERY_KEY});
        }
    }, [isLastPendingMutation, queryClient]);

    const updateSectionEnabledMutation = useUpdateManagementMcpToolSectionEnabledMutation({
        onError: restoreCategories,
        onMutate: ({enabled, section: sectionId}) =>
            patchCategories({
                patchTool: (tool) => (tool.section === sectionId ? {...tool, enabled: enabled && tool.enabled} : tool),
                section: (section) =>
                    section.id === sectionId
                        ? markRefreshing(
                              {
                                  ...section,
                                  areas: section.areas.map((area) => markRefreshing(area, enabled)),
                                  enabled,
                              },
                              enabled
                          )
                        : section,
            }),
        onSettled: invalidateCategories,
        scope: MANAGEMENT_MCP_TOOL_SETTINGS_MUTATION_SCOPE,
    });

    const updateAreaEnabledMutation = useUpdateManagementMcpToolAreaEnabledMutation({
        onError: restoreCategories,
        onMutate: ({area: areaId, enabled}) =>
            patchCategories({
                area: (area) => (area.id === areaId ? markRefreshing({...area, enabled}, enabled) : area),
                patchTool: (tool) => (tool.area === areaId ? {...tool, enabled: enabled && tool.enabled} : tool),
            }),
        onSettled: invalidateCategories,
        scope: MANAGEMENT_MCP_TOOL_SETTINGS_MUTATION_SCOPE,
    });

    const updateToolEnabledMutation = useUpdateManagementMcpToolEnabledMutation({
        onError: restoreCategories,
        onMutate: ({enabled, toolName}) =>
            patchCategories({
                patchTool: (tool) => (tool.name === toolName ? {...tool, enabled} : tool),
            }),
        onSettled: invalidateCategories,
        scope: MANAGEMENT_MCP_TOOL_SETTINGS_MUTATION_SCOPE,
    });

    const setAreaEnabled = useCallback(
        (area: ManagementMcpToolAreaId, enabled: boolean) => updateAreaEnabledMutation.mutate({area, enabled}),
        [updateAreaEnabledMutation]
    );

    const setSectionEnabled = useCallback(
        (section: ManagementMcpToolSectionId, enabled: boolean) =>
            updateSectionEnabledMutation.mutate({enabled, section}),
        [updateSectionEnabledMutation]
    );

    const setToolEnabled = useCallback(
        (toolName: string, enabled: boolean) => updateToolEnabledMutation.mutate({enabled, toolName}),
        [updateToolEnabledMutation]
    );

    return {
        error,
        isLoading,
        sections: sectionsData?.managementMcpToolSections ?? [],
        setAreaEnabled,
        setSectionEnabled,
        setToolEnabled,
    };
};

export default useManagementMcpTools;
