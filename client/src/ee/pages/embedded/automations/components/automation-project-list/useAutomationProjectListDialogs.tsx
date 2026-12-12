import {AutomationProjectConfigurationsQuery, AutomationProjectsQuery} from '@/shared/middleware/graphql';
import {useState} from 'react';

import AutomationProjectConfigurationDialog from '../automation-project-configuration-dialog/AutomationProjectConfigurationDialog';
import AutomationProjectPublishDialog from '../automation-project-publish-dialog/AutomationProjectPublishDialog';

type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];
type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];

interface ConfigurationDialogStateI {
    configuration?: AutomationProjectConfigurationType;
    project: AutomationProjectType;
    updateProjectVersion?: boolean;
}

export const useAutomationProjectListDialogs = (onConfigurationSaved: (projectId: string) => void) => {
    const [configurationDialog, setConfigurationDialog] = useState<ConfigurationDialogStateI | undefined>();
    const [publishDialogProject, setPublishDialogProject] = useState<AutomationProjectType | undefined>();

    const dialogs = (
        <>
            {configurationDialog && (
                <AutomationProjectConfigurationDialog
                    configuration={configurationDialog.configuration}
                    onClose={() => setConfigurationDialog(undefined)}
                    onSuccess={() => onConfigurationSaved(configurationDialog.project.id)}
                    project={configurationDialog.project}
                    updateProjectVersion={configurationDialog.updateProjectVersion}
                />
            )}

            {publishDialogProject && (
                <AutomationProjectPublishDialog
                    onClose={() => setPublishDialogProject(undefined)}
                    project={publishDialogProject}
                />
            )}
        </>
    );

    return {
        dialogs,
        openConfigurationDialog: setConfigurationDialog,
        openPublishDialog: setPublishDialogProject,
    };
};
