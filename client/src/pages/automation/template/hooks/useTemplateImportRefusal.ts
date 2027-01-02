import {DATA_SYNCS_DIRECTORY, TemplateContentI} from '@/pages/automation/template/utils/templateContents';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';

interface UseTemplateImportRefusalPropsI {
    contents?: TemplateContentI[];
    workflowCount: number;
}

export const useTemplateImportRefusal = ({
    contents = [],
    workflowCount,
}: UseTemplateImportRefusalPropsI): string | undefined => {
    const isTenantAdmin = useIsTenantAdmin();

    const needsTenantAdmin = workflowCount > 0 || contents.some(({directory}) => directory === DATA_SYNCS_DIRECTORY);

    return needsTenantAdmin && !isTenantAdmin
        ? 'Importing this template currently needs an organization admin.'
        : undefined;
};
