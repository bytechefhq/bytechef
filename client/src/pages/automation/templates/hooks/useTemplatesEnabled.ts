import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';

interface TemplatesEnabledI {
    catalogEnabled: boolean;
    templatesEnabled: boolean;
}

export const useTemplatesEnabled = (): TemplatesEnabledI => {
    const catalogEnabled = useApplicationInfoStore((state) => state.workflowTemplates.enabled);
    const isEnterpriseEdition = useApplicationInfoStore((state) => state.application?.edition === EditionType.EE);

    return {catalogEnabled, templatesEnabled: isEnterpriseEdition || catalogEnabled};
};
