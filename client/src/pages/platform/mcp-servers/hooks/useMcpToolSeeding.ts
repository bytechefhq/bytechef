import useToolSeeding from '@/pages/platform/mcp-servers/hooks/useToolSeeding';
import {
    LoadPropertyOptionsType,
    collectHiddenToolPaths,
    collectPropertyDefaults,
    computeAiFillValues,
    loadNoPropertyOptions,
} from '@/pages/platform/mcp-servers/utils/mcpToolAiFill';
import {
    ClusterElementDefinitionDocument,
    ClusterElementDefinitionQuery,
    ClusterElementDefinitionQueryVariables,
    ComponentOperationType,
    ComponentPropertyDisplayConditionsDocument,
    ComponentPropertyDisplayConditionsQuery,
    ComponentPropertyDisplayConditionsQueryVariables,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {PropertyAllType} from '@/shared/types';
import {QueryClient, useQueryClient} from '@tanstack/react-query';

interface UseMcpToolSeedingParamsI {
    componentName: string;
    componentVersion: number;
    newToolNames: string[];
    seedOptionsInputs?: boolean;
}

interface FetchDisplayConditionsParamsI {
    componentName: string;
    componentVersion: number;
    parameters: Record<string, unknown>;
    queryClient: QueryClient;
    toolName: string;
}

function hasDisplayCondition(properties: PropertyAllType[]): boolean {
    return properties.some((property) => !!property.displayCondition || hasDisplayCondition(property.properties ?? []));
}

async function fetchDisplayConditions({
    componentName,
    componentVersion,
    parameters,
    queryClient,
    toolName,
}: FetchDisplayConditionsParamsI): Promise<Record<string, boolean> | undefined> {
    const variables: ComponentPropertyDisplayConditionsQueryVariables = {
        componentName,
        componentVersion,
        operationName: toolName,
        operationType: ComponentOperationType.ClusterElement,
        parameters,
    };

    try {
        const result = await queryClient.fetchQuery({
            queryFn: fetcher<ComponentPropertyDisplayConditionsQuery, ComponentPropertyDisplayConditionsQueryVariables>(
                ComponentPropertyDisplayConditionsDocument,
                variables
            ),
            queryKey: ['componentPropertyDisplayConditions', variables],
        });

        return result?.componentPropertyDisplayConditions as Record<string, boolean> | undefined;
    } catch {
        return undefined;
    }
}

const loadUnlistedPropertyOptions: LoadPropertyOptionsType = async () => [];

export default function useMcpToolSeeding({
    componentName,
    componentVersion,
    newToolNames,
    seedOptionsInputs = false,
}: UseMcpToolSeedingParamsI) {
    const queryClient = useQueryClient();

    const seedTool = async (toolName: string): Promise<Record<string, string>> => {
        const variables: ClusterElementDefinitionQueryVariables = {
            clusterElementName: toolName,
            componentName,
            componentVersion,
        };

        const definition = await queryClient.fetchQuery({
            queryFn: fetcher<ClusterElementDefinitionQuery, ClusterElementDefinitionQueryVariables>(
                ClusterElementDefinitionDocument,
                variables
            ),
            queryKey: ['clusterElementDefinition', variables],
        });

        const properties = (definition?.clusterElementDefinition?.properties ?? []) as unknown as PropertyAllType[];

        const propertyDefaults = collectPropertyDefaults(properties);

        const hasConditionalProperties = hasDisplayCondition(properties);

        const displayConditions = hasConditionalProperties
            ? await fetchDisplayConditions({
                  componentName,
                  componentVersion,
                  parameters: propertyDefaults,
                  queryClient,
                  toolName,
              })
            : undefined;

        return computeAiFillValues({
            hiddenPaths: collectHiddenToolPaths(properties, displayConditions),
            includeAdvanced: false,
            includeConditional: !hasConditionalProperties || displayConditions !== undefined,
            loadOptions: seedOptionsInputs ? loadUnlistedPropertyOptions : loadNoPropertyOptions,
            optionsLoadable: seedOptionsInputs,
            properties,
            values: propertyDefaults,
        });
    };

    const {getFailedSeedKeys, seededValuesByKey, waitForSeeding} = useToolSeeding({
        keys: newToolNames,
        seed: seedTool,
        seedKey: `${componentName}:${componentVersion}`,
    });

    return {
        aiValuesByTool: seededValuesByKey,
        getFailedSeedKeys,
        waitForSeeding,
    };
}
