import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {ButtonGroup} from '@/components/ui/button-group';
import resetAppQueries from '@/pages/automation/apps/utils/resetAppQueries';
import {getAutomationJourney} from '@/pages/automation/journey/getAutomationJourney';
import handleImportProject from '@/pages/automation/project/utils/handleImportProject';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ImportCodeWorkflowDialog from '@/pages/platform/code-workflow/components/ImportCodeWorkflowDialog';
import BetaBadge from '@/shared/components/BetaBadge';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import useButtonGroupDropdownAlign from '@/shared/hooks/useButtonGroupDropdownAlign';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useImportProjectMutation} from '@/shared/mutations/automation/projects.mutations';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useQueryClient} from '@tanstack/react-query';
import {ChevronDownIcon, CodeIcon, FileUpIcon, LayoutTemplateIcon, PlusIcon, UploadIcon} from 'lucide-react';
import {ReactNode, useRef, useState} from 'react';
import {useNavigate} from 'react-router-dom';
import {toast} from 'sonner';

import NewCodeWorkflowDialog from './NewCodeWorkflowDialog';
import ProjectDialog from './ProjectDialog';

export const FIRST_RUN_JOURNEY = getAutomationJourney([], []);

interface UseNewProjectActionsProps {
    onProjectCreated: (projectId: number) => void;
}

interface NewProjectActionsI {
    dialogs: ReactNode;
    emptyStateButton: ReactNode;
    headerButton: ReactNode;
}

export const useNewProjectActions = ({onProjectCreated}: UseNewProjectActionsProps): NewProjectActionsI => {
    const [showImportCodeWorkflowDialog, setShowImportCodeWorkflowDialog] = useState(false);
    const [showNewCodeWorkflowDialog, setShowNewCodeWorkflowDialog] = useState(false);

    const fileInputRef = useRef<HTMLInputElement>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const isEnterpriseEdition = useApplicationInfoStore((state) => state.application?.edition === EditionType.EE);
    const workflowTemplatesEnabled = useApplicationInfoStore((state) => state.workflowTemplates.enabled);

    const navigate = useNavigate();

    const canCreateProject = useHasWorkspaceScope(currentWorkspaceId, 'PROJECT_CREATE');

    const {captureEmptyStateAction, captureProjectImported} = useAnalytics();

    const {alignOffset, buttonGroupRef, dropdownMenuTriggerRef, handleOpenChange} = useButtonGroupDropdownAlign();

    const queryClient = useQueryClient();

    const importProjectMutation = useImportProjectMutation({
        onSuccess: () => {
            captureProjectImported();

            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            resetAppQueries(queryClient);

            toast('Project is imported.');
        },
    });

    const handleProjectDialogSuccess = (projectId: number | void) => {
        if (projectId) {
            onProjectCreated(projectId);
        }
    };

    const moreCreateOptions = (
        <>
            <ProjectDialog
                onSuccess={handleProjectDialogSuccess}
                project={undefined}
                triggerNode={
                    <DropdownMenuItem
                        icon={<PlusIcon />}
                        label="New Project"
                        onSelect={(event) => event.preventDefault()}
                    />
                }
            />

            {workflowTemplatesEnabled && (
                <DropdownMenuItem
                    icon={<LayoutTemplateIcon />}
                    label="From Template"
                    onClick={() => navigate('/automation/projects/templates')}
                />
            )}

            <DropdownMenuItem
                icon={<UploadIcon />}
                label="Import Project"
                onClick={() => fileInputRef.current?.click()}
            />

            {isEnterpriseEdition && (
                <>
                    <DropdownMenuSeparator />

                    <DropdownMenuItem onClick={() => setShowNewCodeWorkflowDialog(true)}>
                        <CodeIcon />

                        <span>New Code Project</span>

                        <BetaBadge className="ml-auto" />
                    </DropdownMenuItem>

                    <DropdownMenuItem onClick={() => setShowImportCodeWorkflowDialog(true)}>
                        <FileUpIcon />

                        <span>Import Code Project</span>

                        <BetaBadge className="ml-auto" />
                    </DropdownMenuItem>
                </>
            )}
        </>
    );

    const headerButton = (
        <ButtonGroup>
            <ProjectDialog
                claimsCreateIntent={true}
                onSuccess={handleProjectDialogSuccess}
                project={undefined}
                triggerNode={
                    <Button aria-label="Create Project" onSelect={(event) => event.preventDefault()}>
                        New Project
                    </Button>
                }
            />

            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    <Button aria-label="More create options">
                        <ChevronDownIcon />
                    </Button>
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end">{moreCreateOptions}</DropdownMenuContent>
            </DropdownMenu>
        </ButtonGroup>
    );

    const emptyStateButton = (
        <ButtonGroup className="mx-auto" ref={buttonGroupRef}>
            <ProjectDialog
                claimsCreateIntent={true}
                onSuccess={handleProjectDialogSuccess}
                project={undefined}
                triggerNode={
                    <Button
                        aria-label="Create Project"
                        label="Create Project"
                        onClick={() => captureEmptyStateAction('projects', 'create_project', FIRST_RUN_JOURNEY.stage)}
                    />
                }
            />

            <DropdownMenu onOpenChange={handleOpenChange}>
                <DropdownMenuTrigger asChild>
                    <Button aria-label="More create options" ref={dropdownMenuTriggerRef}>
                        <ChevronDownIcon />
                    </Button>
                </DropdownMenuTrigger>

                <DropdownMenuContent align="start" alignOffset={alignOffset}>
                    {moreCreateOptions}
                </DropdownMenuContent>
            </DropdownMenu>
        </ButtonGroup>
    );

    const dialogs = (
        <>
            <input
                accept=".zip"
                onChange={(event) => handleImportProject(event, currentWorkspaceId!, importProjectMutation)}
                ref={fileInputRef}
                style={{display: 'none'}}
                type="file"
            />

            {showImportCodeWorkflowDialog && (
                <ImportCodeWorkflowDialog
                    deployUrl="/api/automation/internal/projects/deploy"
                    description="Upload a built code project. If a project with the same name exists, it is redeployed."
                    fileFieldName="projectFile"
                    formFields={{workspaceId: String(currentWorkspaceId)}}
                    onClose={() => setShowImportCodeWorkflowDialog(false)}
                    onImported={() => queryClient.invalidateQueries({queryKey: ProjectKeys.projects})}
                    title="Import Code Project"
                />
            )}

            {showNewCodeWorkflowDialog && <NewCodeWorkflowDialog onClose={() => setShowNewCodeWorkflowDialog(false)} />}
        </>
    );

    return {
        dialogs,
        emptyStateButton: canCreateProject ? emptyStateButton : null,
        headerButton: canCreateProject ? headerButton : null,
    };
};
