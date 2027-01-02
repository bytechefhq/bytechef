import {AutomationProjectConfigurationsQuery, AutomationProjectsQuery} from '@/shared/middleware/graphql';
import {useState} from 'react';

import AutomationConfigurationRow from './AutomationConfigurationRow';

type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];
type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];

interface AutomationConfigurationRowsProps {
    configurations: AutomationProjectConfigurationType[];
    onEdit: (configuration: AutomationProjectConfigurationType) => void;
    onUpdateVersion: (configuration: AutomationProjectConfigurationType) => void;
    project: AutomationProjectType;
}

const AutomationConfigurationRows = ({
    configurations,
    onEdit,
    onUpdateVersion,
    project,
}: AutomationConfigurationRowsProps) => {
    const [closedConfigurationIds, setClosedConfigurationIds] = useState<Set<string>>(() => new Set());

    const handleOpenChange = (configurationId: string, open: boolean) =>
        setClosedConfigurationIds((previousClosedConfigurationIds) => {
            const nextClosedConfigurationIds = new Set(previousClosedConfigurationIds);

            if (open) {
                nextClosedConfigurationIds.delete(configurationId);
            } else {
                nextClosedConfigurationIds.add(configurationId);
            }

            return nextClosedConfigurationIds;
        });

    return (
        <ul aria-label="Configurations" className="@container/list2">
            {configurations.map((configuration) => (
                <AutomationConfigurationRow
                    configuration={configuration}
                    configurations={configurations}
                    key={configuration.id}
                    onEdit={onEdit}
                    onOpenChange={(open) => handleOpenChange(configuration.id, open)}
                    onUpdateVersion={onUpdateVersion}
                    open={!closedConfigurationIds.has(configuration.id)}
                    project={project}
                />
            ))}
        </ul>
    );
};

export default AutomationConfigurationRows;
