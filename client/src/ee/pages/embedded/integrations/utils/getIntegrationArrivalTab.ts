import {isIntegrationConnectionOnly} from '@/ee/pages/embedded/shared/integrationPublication';
import {Integration} from '@/ee/shared/middleware/embedded/configuration';

import {IntegrationListItemTabType} from '../components/integration-list/IntegrationListItemTabs';

export const getIntegrationArrivalTab = (integration: Integration): IntegrationListItemTabType | undefined => {
    const connectionOnly = isIntegrationConnectionOnly(integration);

    const expandable =
        connectionOnly ||
        (integration.integrationWorkflowIds?.length ?? 0) > 0 ||
        integration.developmentConfigurationCount !== 0;

    if (!expandable) {
        return undefined;
    }

    return connectionOnly ? 'actions' : 'workflows';
};
