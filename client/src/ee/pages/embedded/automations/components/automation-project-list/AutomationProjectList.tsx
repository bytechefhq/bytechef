import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import {LIST_ROW_ARRIVED_CLASS_NAME, useListArrival} from '@/shared/hooks/useListArrival';
import {useRetainedListState} from '@/shared/hooks/useRetainedListState';
import {AutomationProjectTagsQuery, AutomationProjectsQuery} from '@/shared/middleware/graphql';
import {useEffect, useMemo} from 'react';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import AutomationProjectListItem from './AutomationProjectListItem';
import AutomationProjectListItemPanel from './AutomationProjectListItemPanel';
import {AutomationProjectListItemTabType} from './AutomationProjectListItemTabs';
import {useAutomationProjectListDialogs} from './useAutomationProjectListDialogs';

type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];
type EmbeddedTagType = AutomationProjectTagsQuery['automationProjectTags'][number];

interface AutomationProjectListProps {
    newlyCreatedProjectId?: string;
    onCreateWorkflow: (projectId: string) => void;
    onDeleteWorkflow: (workflowUuid: string) => void;
    onEditProject: (project: AutomationProjectType) => void;
    onEditProjectSource: (projectId: string) => void;
    onEditWorkflow: (workflow: AutomationProjectType['workflowTemplates'][number]) => void;
    onImportWorkflow: (projectId: string) => void;
    onSelectWorkflow: (workflowUuid: string) => void;
    onUpdateTags: (project: AutomationProjectType, tagNames: string[]) => void;
    projects: Array<AutomationProjectType>;
    tags: EmbeddedTagType[];
}

const AutomationProjectList = ({
    newlyCreatedProjectId,
    onCreateWorkflow,
    onDeleteWorkflow,
    onEditProject,
    onEditProjectSource,
    onEditWorkflow,
    onImportWorkflow,
    onSelectWorkflow,
    onUpdateTags,
    projects,
    tags,
}: AutomationProjectListProps) => {
    const [searchParams, setSearchParams] = useSearchParams();

    const [activeTabs, setActiveTabs] = useRetainedListState<Record<string, AutomationProjectListItemTabType>>(
        'embeddedAutomationActiveTabs',
        (retainedActiveTabs) => {
            const projectId = searchParams.get('projectId');

            return projectId && searchParams.get('tab') === 'configurations'
                ? {...retainedActiveTabs, [projectId]: 'configurations'}
                : {...retainedActiveTabs};
        }
    );
    const [openProjectIds, setOpenProjectIds] = useRetainedListState<Set<string>>(
        'embeddedAutomationOpenProjectIds',
        (retainedOpenProjectIds) => {
            const projectId = searchParams.get('projectId');
            const initialOpenProjectIds = new Set(retainedOpenProjectIds);

            if (projectId) {
                initialOpenProjectIds.add(projectId);
            }

            return initialOpenProjectIds;
        }
    );

    const handleConfigurationSaved = (projectId: string) => {
        setActiveTabs((previousActiveTabs) => ({...previousActiveTabs, [projectId]: 'configurations'}));

        setOpenProjectIds((previousOpenProjectIds) => new Set(previousOpenProjectIds).add(projectId));
    };

    const {dialogs, openConfigurationDialog, openPublishDialog} =
        useAutomationProjectListDialogs(handleConfigurationSaved);

    const projectIds = useMemo(() => projects.map((project) => project.id), [projects]);

    const handleProjectArrive = (arrivedProjectId: string) => {
        const requestedTab = searchParams.get('tab') === 'configurations' ? 'configurations' : 'workflows';

        setActiveTabs((previousActiveTabs) => ({...previousActiveTabs, [arrivedProjectId]: requestedTab}));

        setOpenProjectIds((previousOpenProjectIds) => new Set(previousOpenProjectIds).add(arrivedProjectId));
    };

    const {arrivedId: arrivedProjectId} = useListArrival({
        itemIds: projectIds,
        itemName: 'project',
        onArrive: handleProjectArrive,
        paramName: 'projectId',
    });

    useEffect(() => {
        if (!searchParams.has('projectId') && !searchParams.has('tab')) {
            return;
        }

        const remainingSearchParams = new URLSearchParams(searchParams);

        remainingSearchParams.delete('projectId');
        remainingSearchParams.delete('tab');

        setSearchParams(remainingSearchParams, {replace: true});
    }, [searchParams, setSearchParams]);

    useEffect(() => {
        if (newlyCreatedProjectId) {
            setOpenProjectIds((previousOpenProjectIds) => {
                const nextOpenProjectIds = new Set(previousOpenProjectIds);

                nextOpenProjectIds.add(newlyCreatedProjectId);

                return nextOpenProjectIds;
            });
        }
    }, [newlyCreatedProjectId, setOpenProjectIds]);

    return (
        <div className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
            {projects.map((project) => (
                <Collapsible
                    className={twMerge(
                        'group mb-2 rounded border border-border/50',
                        project.id === arrivedProjectId && LIST_ROW_ARRIVED_CLASS_NAME
                    )}
                    data-list-arrival={project.id === arrivedProjectId || undefined}
                    key={project.id}
                    onOpenChange={(open) => {
                        setOpenProjectIds((previousOpenProjectIds) => {
                            const nextOpenProjectIds = new Set(previousOpenProjectIds);

                            if (open) {
                                nextOpenProjectIds.add(project.id);
                            } else {
                                nextOpenProjectIds.delete(project.id);
                            }

                            return nextOpenProjectIds;
                        });
                    }}
                    open={openProjectIds.has(project.id)}
                >
                    <AutomationProjectListItem
                        onCreateConfiguration={(selectedProject) => openConfigurationDialog({project: selectedProject})}
                        onCreateWorkflow={onCreateWorkflow}
                        onEditProject={onEditProject}
                        onEditProjectSource={onEditProjectSource}
                        onImportWorkflow={onImportWorkflow}
                        onPublishProject={() => openPublishDialog(project)}
                        onSelectWorkflow={onSelectWorkflow}
                        onUpdateTags={onUpdateTags}
                        project={project}
                        tags={tags}
                    />

                    <CollapsibleContent className="mt-1 mr-3 mb-3 ml-11">
                        <AutomationProjectListItemPanel
                            activeTab={activeTabs[project.id] || 'workflows'}
                            onCreateConfiguration={() => openConfigurationDialog({project})}
                            onCreateWorkflow={onCreateWorkflow}
                            onDeleteWorkflow={onDeleteWorkflow}
                            onEditConfiguration={(configuration) => openConfigurationDialog({configuration, project})}
                            onEditWorkflow={onEditWorkflow}
                            onImportWorkflow={onImportWorkflow}
                            onPublishProject={() => openPublishDialog(project)}
                            onSelectWorkflow={onSelectWorkflow}
                            onTabChange={(tab) =>
                                setActiveTabs((previousActiveTabs) => ({...previousActiveTabs, [project.id]: tab}))
                            }
                            onUpdateConfigurationVersion={(configuration) =>
                                openConfigurationDialog({configuration, project, updateProjectVersion: true})
                            }
                            project={project}
                        />
                    </CollapsibleContent>
                </Collapsible>
            ))}

            {dialogs}
        </div>
    );
};

export default AutomationProjectList;
