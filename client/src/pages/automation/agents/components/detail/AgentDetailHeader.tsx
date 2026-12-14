import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {ButtonGroup} from '@/components/ui/button-group';
import AgentDialog from '@/pages/automation/agents/components/AgentDialog';
import DeleteAgentAlertDialog from '@/pages/automation/agents/components/DeleteAgentAlertDialog';
import AgentTabButtons from '@/pages/automation/agents/components/detail/AgentTabButtons';
import useAgentActions from '@/pages/automation/agents/hooks/useAgentActions';
import exportAgent from '@/pages/automation/agents/utils/agentImportExport';
import invalidateAgentQueries from '@/pages/automation/agents/utils/invalidateAgentQueries';
import ProjectVersionHistorySheet from '@/pages/automation/project/components/ProjectVersionHistorySheet';
import DeployButton from '@/pages/automation/project/components/project-header/components/DeployButton';
import SettingsMenu from '@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu';
import LoadingIndicator from '@/shared/components/LoadingIndicator';
import PublishPopover from '@/shared/components/PublishPopover';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import Header from '@/shared/layout/Header';
import {Project, ProjectStatus} from '@/shared/middleware/automation/configuration';
import {useAiAgentVersionsQuery} from '@/shared/middleware/graphql';
import {usePublishProjectMutation} from '@/shared/mutations/automation/projects.mutations';
import {ProjectVersionKeys} from '@/shared/queries/automation/projectVersions.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {onlineManager, useIsMutating, useQueryClient} from '@tanstack/react-query';
import {PlayIcon, RocketIcon, SparklesIcon} from 'lucide-react';
import {ReactNode, useMemo, useState, useSyncExternalStore} from 'react';
import {toast} from 'sonner';

const getOnlineStatus = () => onlineManager.isOnline();

const subscribeToOnlineStatus = (onOnlineStatusChange: () => void) => onlineManager.subscribe(onOnlineStatusChange);

interface AgentDetailHeaderProps {
    description?: string | null;
    id: string;
    leading?: ReactNode;
    onAskCopilot?: () => void;
    onToggleTestPanel: () => void;
    project?: Project;
    projectId: string;
    testPanelOpen: boolean;
    title: string;
}

const AgentDetailHeader = ({
    description,
    id,
    leading,
    onAskCopilot,
    onToggleTestPanel,
    project,
    projectId,
    testPanelOpen,
    title,
}: AgentDetailHeaderProps) => {
    const [showVersionHistorySheet, setShowVersionHistorySheet] = useState(false);

    const isOnline = useSyncExternalStore(subscribeToOnlineStatus, getOnlineStatus);
    const isSaving = useIsMutating();

    const queryClient = useQueryClient();

    const {
        deleteAgentMutation,
        handleConfirmDelete,
        handleDeleteClick,
        setShowDeleteConfirmDialog,
        setShowEditDialog,
        showDeleteConfirmDialog,
        showEditDialog,
    } = useAgentActions({
        agentId: id,
        navigateOnDelete: true,
    });

    const {data: agentVersionsData} = useAiAgentVersionsQuery({id}, {enabled: showVersionHistorySheet});

    const publishProjectMutation = usePublishProjectMutation({
        onSuccess: () => {
            invalidateAgentQueries(queryClient);

            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
            void queryClient.invalidateQueries({queryKey: ProjectVersionKeys.projectProjectVersions(+projectId)});

            toast.success('The project has been published.');
        },
    });

    const handlePublishSubmit = ({description, onSuccess}: {description?: string; onSuccess: () => void}) => {
        publishProjectMutation.mutate({id: +projectId, publishProjectRequest: {description}}, {onSuccess});
    };

    const handleExportClick = async () => {
        try {
            await exportAgent(id, title);
        } catch (error) {
            toast.error(error instanceof Error ? error.message : 'Failed to export the agent.');
        }
    };

    const agentVersions = useMemo(
        () =>
            (agentVersionsData?.aiAgentVersions ?? []).map((agentVersion) => ({
                description: agentVersion.description ?? undefined,
                publishedDate: agentVersion.publishedDate ? new Date(agentVersion.publishedDate) : undefined,
                status: agentVersion.status === 'PUBLISHED' ? ProjectStatus.Published : ProjectStatus.Draft,
                version: agentVersion.version,
            })),
        [agentVersionsData?.aiAgentVersions]
    );

    return (
        <>
            <Header
                centerTitle
                description={description || undefined}
                position="main"
                right={
                    <div className="flex items-center gap-1">
                        {project && (
                            <SettingsMenu
                                firstTab={{
                                    ariaLabel: 'Agent tab',
                                    content: (onCloseDropdownMenu) => (
                                        <AgentTabButtons
                                            isDeletePending={deleteAgentMutation.isPending}
                                            onCloseDropdownMenu={onCloseDropdownMenu}
                                            onDeleteClick={handleDeleteClick}
                                            onExportClick={handleExportClick}
                                            onShowEditDialog={() => setShowEditDialog(true)}
                                            onShowVersionHistorySheet={() => setShowVersionHistorySheet(true)}
                                        />
                                    ),
                                    label: 'Agent',
                                    value: 'agent',
                                }}
                                project={project}
                            />
                        )}

                        <Button
                            aria-label={testPanelOpen ? 'Hide Test Agent panel' : 'Test Agent'}
                            icon={<PlayIcon />}
                            label="Test"
                            onClick={onToggleTestPanel}
                            variant={testPanelOpen ? 'secondary' : 'default'}
                        />

                        <ButtonGroup>
                            <PublishPopover
                                isPending={publishProjectMutation.isPending}
                                onPublishSubmit={handlePublishSubmit}
                                title="Publish Project"
                                tooltip="Publishes every workflow and agent in this project."
                            />

                            {project ? (
                                <DeployButton project={project} />
                            ) : (
                                <Button disabled icon={<RocketIcon />} label="Deploy" variant="outline" />
                            )}
                        </ButtonGroup>

                        {onAskCopilot && (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <Button
                                        aria-label="Ask Copilot"
                                        className="relative"
                                        icon={
                                            <>
                                                <SparklesIcon className="size-4" />

                                                <CopilotBetaTag />
                                            </>
                                        }
                                        onClick={onAskCopilot}
                                        size="icon"
                                        variant="ghost"
                                    />
                                </TooltipTrigger>

                                <TooltipContent>Open Copilot panel (Beta)</TooltipContent>
                            </Tooltip>
                        )}
                    </div>
                }
                title={
                    <div className="flex min-w-0 items-center gap-2">
                        {leading}

                        {(isSaving > 0 || !isOnline) && (
                            <LoadingIndicator
                                className="shrink-0"
                                isFetching={isSaving}
                                isOnline={isOnline}
                                showLabel
                            />
                        )}
                    </div>
                }
            />

            {showEditDialog && (
                <AgentDialog
                    agent={{description, id, title}}
                    key={id}
                    onOpenChange={setShowEditDialog}
                    open={showEditDialog}
                />
            )}

            {showDeleteConfirmDialog && (
                <DeleteAgentAlertDialog
                    agentTitle={title}
                    onClose={() => setShowDeleteConfirmDialog(false)}
                    onDelete={handleConfirmDelete}
                />
            )}

            {showVersionHistorySheet && (
                <ProjectVersionHistorySheet
                    onSheetOpenChange={setShowVersionHistorySheet}
                    projectVersions={agentVersions}
                    sheetOpen={showVersionHistorySheet}
                    title="Agent History"
                />
            )}
        </>
    );
};

export default AgentDetailHeader;
