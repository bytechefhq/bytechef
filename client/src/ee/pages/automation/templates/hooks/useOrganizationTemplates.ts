import {getTemplateCategoryLabel} from '@/pages/automation/templates/constants/templateCategories';
import {matchesTemplateQuery} from '@/pages/automation/templates/project-templates/utils/projectTemplateGallery';
import {
    OrganizationTemplateType,
    OrganizationTemplatesQuery,
    useOrganizationTemplatesQuery,
} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useMemo} from 'react';

export type OrganizationTemplateItemType = OrganizationTemplatesQuery['organizationTemplates'][number];

interface UseOrganizationTemplatesPropsI {
    category?: string;
    query?: string;
    type: OrganizationTemplateType;
}

interface OrganizationTemplatesI {
    allOrganizationTemplates: OrganizationTemplateItemType[];
    isEnterpriseEdition: boolean;
    isError: boolean;
    isFetching: boolean;
    isLoading: boolean;
    organizationTemplates: OrganizationTemplateItemType[];
    refetch: () => void;
    searchMatches: OrganizationTemplateItemType[];
}

const splitCamelCase = (text: string) => text.replace(/(\p{Ll}|\p{N})(\p{Lu})/gu, '$1 $2');

export const useOrganizationTemplates = ({
    category,
    query,
    type,
}: UseOrganizationTemplatesPropsI): OrganizationTemplatesI => {
    const isEnterpriseEdition = useApplicationInfoStore((state) => state.application?.edition === EditionType.EE);

    const {data, isError, isFetching, isPending, refetch} = useOrganizationTemplatesQuery(
        {type},
        {enabled: isEnterpriseEdition, retry: 1}
    );

    const allOrganizationTemplates = useMemo(() => data?.organizationTemplates ?? [], [data]);

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery(
        {actionDefinitions: true, clusterElementDefinitions: true, triggerDefinitions: true},
        allOrganizationTemplates.length > 0
    );

    const searchMatches = useMemo(() => {
        const titlesByComponentName = new Map(
            (componentDefinitions ?? []).map(({name, title}): [string, string | undefined] => [name, title])
        );

        return allOrganizationTemplates.filter(({categories, componentNames, description, name}) =>
            matchesTemplateQuery(
                {
                    apps: componentNames.map((componentName) => ({
                        title: titlesByComponentName.get(componentName) || splitCamelCase(componentName),
                    })),
                    categoryLabels: categories.map(getTemplateCategoryLabel),
                    description,
                    name,
                },
                query
            )
        );
    }, [allOrganizationTemplates, componentDefinitions, query]);

    const organizationTemplates = useMemo(
        () => (category ? searchMatches.filter(({categories}) => categories.includes(category)) : searchMatches),
        [category, searchMatches]
    );

    return {
        allOrganizationTemplates,
        isEnterpriseEdition,
        isError: isError && !data,
        isFetching,
        isLoading: isEnterpriseEdition && isPending,
        organizationTemplates,
        refetch: () => void refetch(),
        searchMatches,
    };
};
