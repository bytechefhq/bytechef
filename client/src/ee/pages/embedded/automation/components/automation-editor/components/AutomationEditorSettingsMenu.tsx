import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {
    CopyPlusIcon,
    DownloadIcon,
    EditIcon,
    HistoryIcon,
    PlusIcon,
    SettingsIcon,
    Trash2Icon,
    UploadIcon,
} from 'lucide-react';
import {useState} from 'react';

interface AutomationEditorSettingsMenuProps {
    codeWorkflowProject?: boolean;
    onDeleteProjectClick: () => void;
    onDeleteWorkflowClick: () => void;
    onDuplicateProjectClick: () => void;
    onDuplicateWorkflowClick: () => void;
    onEditProjectClick: () => void;
    onEditWorkflowClick: () => void;
    onExportProjectClick: () => void;
    onExportWorkflowClick: () => void;
    onImportWorkflowClick: () => void;
    onNewWorkflowClick: () => void;
    onProjectHistoryClick: () => void;
}

const AutomationEditorSettingsMenu = ({
    codeWorkflowProject = false,
    onDeleteProjectClick,
    onDeleteWorkflowClick,
    onDuplicateProjectClick,
    onDuplicateWorkflowClick,
    onEditProjectClick,
    onEditWorkflowClick,
    onExportProjectClick,
    onExportWorkflowClick,
    onImportWorkflowClick,
    onNewWorkflowClick,
    onProjectHistoryClick,
}: AutomationEditorSettingsMenuProps) => {
    const [open, setOpen] = useState(false);

    const canCreateProject = useHasEmbeddedScope('INTEGRATION_CREATE', UNION_ENVIRONMENT_ID);
    const canCreateWorkflow = useHasEmbeddedScope('WORKFLOW_CREATE', DEVELOPMENT_ENVIRONMENT);
    const canDeleteProject = useHasEmbeddedScope('INTEGRATION_DELETE', UNION_ENVIRONMENT_ID);
    const canDeleteWorkflow = useHasEmbeddedScope('WORKFLOW_DELETE', DEVELOPMENT_ENVIRONMENT);
    const canEditWorkflow = useHasEmbeddedScope('WORKFLOW_EDIT', DEVELOPMENT_ENVIRONMENT);
    const canManageProjectSettings = useHasEmbeddedScope('INTEGRATION_SETTINGS', UNION_ENVIRONMENT_ID);

    const projectMenuItems = (
        <>
            {canManageProjectSettings && (
                <DropdownMenuItem
                    icon={<EditIcon />}
                    label="Edit"
                    onClick={() => {
                        setOpen(false);
                        onEditProjectClick();
                    }}
                />
            )}

            {!codeWorkflowProject && canCreateProject && (
                <DropdownMenuItem
                    icon={<CopyPlusIcon />}
                    label="Duplicate"
                    onClick={() => {
                        setOpen(false);
                        onDuplicateProjectClick();
                    }}
                />
            )}

            <DropdownMenuItem
                icon={<DownloadIcon />}
                label="Export"
                onClick={() => {
                    setOpen(false);
                    onExportProjectClick();
                }}
            />

            <DropdownMenuSeparator />

            {!codeWorkflowProject && canCreateWorkflow && (
                <>
                    <DropdownMenuItem
                        icon={<PlusIcon />}
                        label="New Workflow"
                        onClick={() => {
                            setOpen(false);
                            onNewWorkflowClick();
                        }}
                    />

                    <DropdownMenuItem
                        icon={<UploadIcon />}
                        label="Import Workflow"
                        onClick={() => {
                            setOpen(false);
                            onImportWorkflowClick();
                        }}
                    />

                    <DropdownMenuSeparator />
                </>
            )}

            <DropdownMenuItem
                icon={<HistoryIcon />}
                label="Project History"
                onClick={() => {
                    setOpen(false);
                    onProjectHistoryClick();
                }}
            />

            {canDeleteProject && (
                <>
                    <DropdownMenuSeparator />

                    <DropdownMenuItem
                        icon={<Trash2Icon />}
                        label="Delete"
                        onClick={() => {
                            setOpen(false);
                            onDeleteProjectClick();
                        }}
                        variant="destructive"
                    />
                </>
            )}
        </>
    );

    return (
        <DropdownMenu onOpenChange={setOpen} open={open}>
            <Tooltip>
                <DropdownMenuTrigger
                    asChild
                    className="cursor-pointer data-[state=open]:bg-surface-brand-secondary data-[state=open]:text-content-brand-primary"
                >
                    <TooltipTrigger asChild>
                        <Button aria-label="Settings" icon={<SettingsIcon />} size="icon" variant="ghost" />
                    </TooltipTrigger>
                </DropdownMenuTrigger>

                <TooltipContent>
                    {codeWorkflowProject ? 'Project settings' : 'Project and workflow settings'}
                </TooltipContent>
            </Tooltip>

            <DropdownMenuContent align="end">
                {codeWorkflowProject ? (
                    projectMenuItems
                ) : (
                    <Tabs aria-label="Settings menu" defaultValue="workflow">
                        <TabsList className="rounded-none">
                            <TabsTrigger
                                aria-label="Workflow tab"
                                className="w-1/2 px-9 py-1 data-[state=active]:shadow-none"
                                value="workflow"
                            >
                                Workflow
                            </TabsTrigger>

                            <TabsTrigger
                                aria-label="Project tab"
                                className="w-1/2 px-9 py-1 data-[state=active]:shadow-none"
                                value="project"
                            >
                                Project
                            </TabsTrigger>
                        </TabsList>

                        <TabsContent className="mt-0" value="workflow">
                            {canEditWorkflow && (
                                <DropdownMenuItem
                                    icon={<EditIcon />}
                                    label="Edit"
                                    onClick={() => {
                                        setOpen(false);
                                        onEditWorkflowClick();
                                    }}
                                />
                            )}

                            {canCreateWorkflow && (
                                <DropdownMenuItem
                                    icon={<CopyPlusIcon />}
                                    label="Duplicate"
                                    onClick={() => {
                                        setOpen(false);
                                        onDuplicateWorkflowClick();
                                    }}
                                />
                            )}

                            <DropdownMenuItem
                                icon={<DownloadIcon />}
                                label="Export"
                                onClick={() => {
                                    setOpen(false);
                                    onExportWorkflowClick();
                                }}
                            />

                            {canDeleteWorkflow && (
                                <>
                                    <DropdownMenuSeparator />

                                    <DropdownMenuItem
                                        icon={<Trash2Icon />}
                                        label="Delete"
                                        onClick={() => {
                                            setOpen(false);
                                            onDeleteWorkflowClick();
                                        }}
                                        variant="destructive"
                                    />
                                </>
                            )}
                        </TabsContent>

                        <TabsContent className="mt-0" value="project">
                            {projectMenuItems}
                        </TabsContent>
                    </Tabs>
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

export default AutomationEditorSettingsMenu;
