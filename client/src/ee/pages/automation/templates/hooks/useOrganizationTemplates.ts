import {
    OrganizationTemplateType,
    OrganizationTemplatesQuery,
    useOrganizationTemplatesQuery,
} from '@/shared/middleware/graphql';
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
    isLoading: boolean;
    organizationTemplates: OrganizationTemplateItemType[];
    searchMatches: OrganizationTemplateItemType[];
}

export const useOrganizationTemplates = ({
    category,
    query,
    type,
}: UseOrganizationTemplatesPropsI): OrganizationTemplatesI => {
    const isEnterpriseEdition = useApplicationInfoStore((state) => state.application?.edition === EditionType.EE);

    const {data, isError, isPending} = useOrganizationTemplatesQuery({type}, {enabled: isEnterpriseEdition, retry: 1});

    const allOrganizationTemplates = useMemo(() => data?.organizationTemplates ?? [], [data]);

    const searchMatches = useMemo(() => {
        if (!query?.trim()) {
            return allOrganizationTemplates;
        }

        const normalizedQuery = query.toLowerCase();

        return allOrganizationTemplates.filter(({description, name}) =>
            [name, description].some((text) => text.toLowerCase().includes(normalizedQuery))
        );
    }, [allOrganizationTemplates, query]);

    const organizationTemplates = useMemo(
        () => (category ? searchMatches.filter(({categories}) => categories.includes(category)) : searchMatches),
        [category, searchMatches]
    );

    return {
        allOrganizationTemplates,
        isEnterpriseEdition,
        isError: isError && !data,
        isLoading: isEnterpriseEdition && isPending,
        organizationTemplates,
        searchMatches,
    };
};
