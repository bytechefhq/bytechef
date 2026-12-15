import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AgentDialog from '@/pages/automation/agents/components/AgentDialog';
import DeleteAgentAlertDialog from '@/pages/automation/agents/components/DeleteAgentAlertDialog';
import AgentTabButtons from '@/pages/automation/agents/components/detail/AgentTabButtons';
import useAgentActions from '@/pages/automation/agents/hooks/useAgentActions';
import exportAgent from '@/pages/automation/agents/utils/agentImportExport';
import ProjectVersionHistorySheet from '@/pages/automation/project/components/ProjectVersionHistorySheet';
import ProjectPublishDeployButtons from '@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons';
import SettingsMenu from '@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu';
import SavingIndicator from '@/shared/components/SavingIndicator';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import Header from '@/shared/layout/Header';
import {Project, ProjectStatus} from '@/shared/middleware/automation/configuration';
import {useAiAgentVersionsQuery} from '@/shared/middleware/graphql';
import {PlayIcon, SparklesIcon} from 'lucide-react';
import {ReactNode, useMemo, useState} from 'react';
import {toast} from 'sonner';

interface AgentDetailHeaderProps {
    description?: string | null;
    id: string;
    leading?: ReactNode;
    onAskCopilot?: () => void;
    onToggleTestPanel: () => void;
    project?: Project;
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
    testPanelOpen,
    title,
}: AgentDetailHeaderProps) => {
    const [showVersionHistorySheet, setShowVersionHistorySheet] = useState(false);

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
                        <Button
                            aria-label={testPanelOpen ? 'Hide Test Agent panel' : 'Test Agent'}
                            icon={<PlayIcon />}
                            label="Test"
                            onClick={onToggleTestPanel}
                        />

                        {project && <ProjectPublishDeployButtons project={project} />}

                        {project && (
                            <SettingsMenu
                                firstTab={{
                                    ariaLabel: 'Agent tab',
                                    content: () => (
                                        <AgentTabButtons
                                            isDeletePending={deleteAgentMutation.isPending}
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

                        <SavingIndicator />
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
