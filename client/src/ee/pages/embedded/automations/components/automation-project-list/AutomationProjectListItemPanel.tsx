import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {ButtonGroup} from '@/components/ui/button-group';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {AutomationProjectConfigurationsQuery, AutomationProjectsQuery} from '@/shared/middleware/graphql';
import {ChevronDownIcon, PlusIcon, UploadIcon} from 'lucide-react';

import AutomationProjectConfigurationList from '../automation-project-configuration-list/AutomationProjectConfigurationList';
import AutomationProjectListItemTabs, {AutomationProjectListItemTabType} from './AutomationProjectListItemTabs';
import AutomationProjectWorkflowList from './AutomationProjectWorkflowList';

type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];
type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];

interface AutomationProjectListItemPanelProps {
    activeTab: AutomationProjectListItemTabType;
    onCreateConfiguration: () => void;
    onCreateWorkflow: (projectId: string) => void;
    onDeleteWorkflow: (workflowUuid: string) => void;
    onEditConfiguration: (configuration: AutomationProjectConfigurationType) => void;
    onEditWorkflow: (workflow: AutomationProjectType['workflowTemplates'][number]) => void;
    onImportWorkflow: (projectId: string) => void;
    onPublishProject: () => void;
    onSelectWorkflow: (workflowUuid: string) => void;
    onTabChange: (tab: AutomationProjectListItemTabType) => void;
    onUpdateConfigurationVersion: (configuration: AutomationProjectConfigurationType) => void;
    project: AutomationProjectType;
}

const AutomationProjectListItemPanel = ({
    activeTab,
    onCreateConfiguration,
    onCreateWorkflow,
    onDeleteWorkflow,
    onEditConfiguration,
    onEditWorkflow,
    onImportWorkflow,
    onPublishProject,
    onSelectWorkflow,
    onTabChange,
    onUpdateConfigurationVersion,
    project,
}: AutomationProjectListItemPanelProps) => {
    const canCreateConfiguration = useHasEmbeddedScope(
        'INTEGRATION_INSTANCE_CONFIGURATION_CREATE',
        DEVELOPMENT_ENVIRONMENT
    );
    const canCreateWorkflow = useHasEmbeddedScope('WORKFLOW_CREATE', DEVELOPMENT_ENVIRONMENT);

    return (
        <AutomationProjectListItemTabs
            actions={
                activeTab === 'workflows'
                    ? !project.codeWorkflowProject &&
                      project.workflowTemplates.length > 0 &&
                      canCreateWorkflow && (
                          <ButtonGroup aria-label="Workflow Creation Actions">
                              <Button
                                  aria-label="Create Workflow"
                                  onClick={() => onCreateWorkflow(project.id)}
                                  size="sm"
                                  variant="secondary"
                              >
                                  <PlusIcon />
                                  New Workflow
                              </Button>

                              <DropdownMenu>
                                  <DropdownMenuTrigger asChild>
                                      <Button
                                          aria-label="More Workflow Creation Actions"
                                          icon={<ChevronDownIcon />}
                                          size="sm"
                                          variant="secondary"
                                      >
                                          <> </>
                                      </Button>
                                  </DropdownMenuTrigger>

                                  <DropdownMenuContent align="end">
                                      <DropdownMenuItem
                                          aria-label="Import Workflow"
                                          icon={<UploadIcon />}
                                          label="Import Workflow"
                                          onClick={() => onImportWorkflow(project.id)}
                                      />
                                  </DropdownMenuContent>
                              </DropdownMenu>
                          </ButtonGroup>
                      )
                    : canCreateConfiguration &&
                      project.published &&
                      project.configurationCount > 0 && (
                          <Button
                              aria-label="Create Configuration"
                              onClick={onCreateConfiguration}
                              size="sm"
                              variant="secondary"
                          >
                              <PlusIcon />
                              New Configuration
                          </Button>
                      )
            }
            activeTab={activeTab}
            configurationsContent={
                <AutomationProjectConfigurationList
                    divided
                    environmentId={DEVELOPMENT_ENVIRONMENT}
                    onCreate={onCreateConfiguration}
                    onEdit={onEditConfiguration}
                    onPublishProject={onPublishProject}
                    onUpdateVersion={onUpdateConfigurationVersion}
                    project={project}
                    showOpenInProject
                />
            }
            onTabChange={onTabChange}
            workflowsContent={
                <AutomationProjectWorkflowList
                    onCreateWorkflow={onCreateWorkflow}
                    onDeleteWorkflow={onDeleteWorkflow}
                    onEditWorkflow={onEditWorkflow}
                    onImportWorkflow={onImportWorkflow}
                    onSelectWorkflow={onSelectWorkflow}
                    project={project}
                />
            }
        />
    );
};

export default AutomationProjectListItemPanel;
