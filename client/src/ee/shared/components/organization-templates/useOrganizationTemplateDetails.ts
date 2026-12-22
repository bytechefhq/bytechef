import {TEMPLATE_CATEGORIES} from '@/pages/automation/templates/constants/templateCategories';
import {useMemo, useState} from 'react';

export const MAX_ORGANIZATION_TEMPLATE_NAME_LENGTH = 256;

export interface OrganizationTemplateDetailsI {
    categories: string[];
    description: string;
    name: string;
}

interface UseOrganizationTemplateDetailsProps {
    defaultName: string;
    organizationTemplate?: OrganizationTemplateDetailsI;
}

const hasSameCategories = (categories: string[], otherCategories: string[]) =>
    categories.length === otherCategories.length && categories.every((category) => otherCategories.includes(category));

export const useOrganizationTemplateDetails = ({
    defaultName,
    organizationTemplate,
}: UseOrganizationTemplateDetailsProps) => {
    const [editedDetails, setEditedDetails] = useState<Partial<OrganizationTemplateDetailsI>>({});

    const details: OrganizationTemplateDetailsI = {
        categories: editedDetails.categories ?? organizationTemplate?.categories ?? [],
        description: editedDetails.description ?? organizationTemplate?.description ?? '',
        name: editedDetails.name ?? organizationTemplate?.name ?? defaultName,
    };

    const isNameTooLong = details.name.length > MAX_ORGANIZATION_TEMPLATE_NAME_LENGTH;
    const isDetailsValid = !!details.name.trim() && !isNameTooLong && !!details.description.trim();

    const hasUnsavedDetails =
        !!organizationTemplate &&
        (details.name !== organizationTemplate.name ||
            details.description !== organizationTemplate.description ||
            !hasSameCategories(details.categories, organizationTemplate.categories));

    const templateCategories = organizationTemplate?.categories;

    const categoryOptions = useMemo(() => {
        const options = TEMPLATE_CATEGORIES.filter(({id}) => id !== 'all').map(({id, label}) => ({label, value: id}));

        const unknownCategories = (templateCategories ?? []).filter(
            (category) => !options.some(({value}) => value === category)
        );

        return [...options, ...unknownCategories.map((category) => ({label: category, value: category}))];
    }, [templateCategories]);

    const handleDetailsChange = (changedDetails: Partial<OrganizationTemplateDetailsI>) =>
        setEditedDetails((currentDetails) => ({...currentDetails, ...changedDetails}));

    return {
        categoryOptions,
        details,
        handleDetailsChange,
        hasUnsavedDetails,
        isDetailsValid,
        isNameTooLong,
        resetDetails: () => setEditedDetails({}),
    };
};
