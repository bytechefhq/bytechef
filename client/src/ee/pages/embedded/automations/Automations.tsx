import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {ButtonGroup} from '@/components/ui/button-group';
import {DropdownMenu, DropdownMenuContent, DropdownMenuTrigger} from '@/components/ui/dropdown-menu';
import {EMBEDDED_AUTOMATIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import ProjectsFilterTitle from '@/pages/automation/projects/components/ProjectsFilterTitle';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    useAutomationProjectCategoriesQuery,
    useAutomationProjectTagsQuery,
    useAutomationProjectsQuery,
} from '@/shared/middleware/graphql';
import {ChevronDownIcon, FilterXIcon, FolderIcon} from 'lucide-react';
import {useSearchParams} from 'react-router-dom';

import AutomationExecutionsSheet from './components/automation-executions-sheet/AutomationExecutionsSheet';
import AutomationProjectList from './components/automation-project-list/AutomationProjectList';
import AutomationProjectsFilterSidebar, {
    AutomationProjectFilterType,
} from './components/automation-projects-filter-sidebar/AutomationProjectsFilterSidebar';
import {useAutomationsPageActions} from './hooks/useAutomationsPageActions';

export const AUTOMATION_STEPS = [
    {id: 'createProject', label: 'Create a project', status: 'current' as const},
    {id: 'addWorkflowTemplates', label: 'Add workflow templates', status: 'upcoming' as const},
    {id: 'releaseConfiguration', label: 'Release a configuration', status: 'upcoming' as const},
];

const Automations = () => {
    const [searchParams] = useSearchParams();

    const {
        data: projectsData,
        error: projectsError,
        isLoading: projectsIsLoading,
    } = useAutomationProjectsQuery({environmentId: String(DEVELOPMENT_ENVIRONMENT)});

    const {data: categoriesData, isLoading: categoriesIsLoading} = useAutomationProjectCategoriesQuery();

    const {data: tagsData, isLoading: tagsIsLoading} = useAutomationProjectTagsQuery();

    const initialLoadComplete = useInitialLoadComplete(projectsIsLoading || categoriesIsLoading || tagsIsLoading);

    const categories = categoriesData?.automationProjectCategories;
    const tags = tagsData?.automationProjectTags;

    const categoryId = searchParams.get('categoryId');
    const tagId = searchParams.get('tagId');

    const filterData = {
        id: categoryId || tagId || undefined,
        type: tagId ? AutomationProjectFilterType.Tag : AutomationProjectFilterType.Category,
    };

    const projects = projectsData?.automationProjects || [];

    const filteredProjects = projects.filter((project) => {
        if (categoryId) {
            return project.categoryId === categoryId;
        }

        if (tagId) {
            return project.tagIds.includes(tagId);
        }

        return true;
    });

    const hasProjects = projects.length > 0;

    const hasActiveFilter = !!categoryId || !!tagId;

    const isFirstRun = !projectsIsLoading && !hasActiveFilter && !hasProjects;

    const {
        canCreateProject,
        createMenuItems,
        dialogs,
        handleCreateWorkflow,
        handleDeleteWorkflow,
        handleEditProject,
        handleEditProjectSource,
        handleEditWorkflow,
        handleImportWorkflow,
        handleNewProject,
        handleUpdateTags,
        newlyCreatedProjectId,
        openWorkflowEditor,
    } = useAutomationsPageActions({categories, projects, tags});

    return (
        <LayoutContainer
            header={
                hasProjects ? (
                    <Header
                        centerTitle={true}
                        position="main"
                        right={
                            canCreateProject && (
                                <ButtonGroup>
                                    <Button aria-label="New Project" label="New Project" onClick={handleNewProject} />

                                    <DropdownMenu>
                                        <DropdownMenuTrigger asChild>
                                            <Button aria-label="More project options">
                                                <ChevronDownIcon />
                                            </Button>
                                        </DropdownMenuTrigger>

                                        <DropdownMenuContent align="end">{createMenuItems}</DropdownMenuContent>
                                    </DropdownMenu>
                                </ButtonGroup>
                            )
                        }
                        title={
                            <ProjectsFilterTitle
                                categories={categories}
                                filterByTag={filterData.type === AutomationProjectFilterType.Tag}
                                filterId={filterData.id}
                                tags={tags}
                            />
                        }
                    />
                ) : (
                    isFirstRun && <Header centerTitle={true} position="main" title="Automations" />
                )
            }
            leftSidebarBody={
                <AutomationProjectsFilterSidebar
                    categories={categories}
                    categoriesIsLoading={categoriesIsLoading}
                    filterData={filterData}
                    tags={tags}
                    tagsIsLoading={tagsIsLoading}
                />
            }
            leftSidebarHeader={<Header title="Automations" />}
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[projectsError]} loading={projectsIsLoading}>
                {filteredProjects.length > 0 ? (
                    <AutomationProjectList
                        newlyCreatedProjectId={newlyCreatedProjectId}
                        onCreateWorkflow={handleCreateWorkflow}
                        onDeleteWorkflow={handleDeleteWorkflow}
                        onEditProject={handleEditProject}
                        onEditProjectSource={handleEditProjectSource}
                        onEditWorkflow={handleEditWorkflow}
                        onImportWorkflow={handleImportWorkflow}
                        onSelectWorkflow={openWorkflowEditor}
                        onUpdateTags={handleUpdateTags}
                        projects={filteredProjects}
                        tags={tags || []}
                    />
                ) : hasActiveFilter ? (
                    <EmptyState
                        description="Try a different filter."
                        icon={<FilterXIcon />}
                        title="No matching projects"
                    />
                ) : canCreateProject ? (
                    <EmptyState
                        actions={
                            <ButtonGroup className="mx-auto">
                                <Button aria-label="Create Project" label="Create Project" onClick={handleNewProject} />

                                <DropdownMenu>
                                    <DropdownMenuTrigger asChild>
                                        <Button aria-label="More project options">
                                            <ChevronDownIcon />
                                        </Button>
                                    </DropdownMenuTrigger>

                                    <DropdownMenuContent align="end">{createMenuItems}</DropdownMenuContent>
                                </DropdownMenu>
                            </ButtonGroup>
                        }
                        description="A project groups the workflow templates that ship with your product. Your connected users start from these templates and adjust their own copies in the embedded workflow builder."
                        docsLink={{href: EMBEDDED_AUTOMATIONS_DOCUMENTATION_URL, label: 'How automations work'}}
                        icon={<FolderIcon />}
                        title="Create your first project"
                    >
                        <JourneySteps aria-label="Getting started" steps={AUTOMATION_STEPS} />
                    </EmptyState>
                ) : (
                    <EmptyState description="There are no projects yet." icon={<FolderIcon />} title="No Projects" />
                )}
            </PageLoader>

            {dialogs}

            <AutomationExecutionsSheet />
        </LayoutContainer>
    );
};

export default Automations;
