import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AiSkillDeleteAlertDialog from '@/pages/automation/ai/skills/components/AiSkillDeleteAlertDialog';
import AiSkillEditDialog from '@/pages/automation/ai/skills/components/AiSkillEditDialog';
import AiSkillListItemTagList from '@/pages/automation/ai/skills/components/AiSkillListItemTagList';
import AiSkillVersionHistorySheet from '@/pages/automation/ai/skills/components/AiSkillVersionHistorySheet';
import useAiSkillListItem from '@/pages/automation/ai/skills/hooks/useAiSkillListItem';
import {AiSkill} from '@/shared/middleware/graphql';
import {handleActivationKeyDown} from '@/shared/util/keyboard-utils';
import {DownloadIcon, EllipsisVerticalIcon, HistoryIcon, PencilIcon, TrashIcon} from 'lucide-react';

interface AiSkillListItemProps {
    deleteSkill: (id: string) => Promise<void>;
    onDownload: (id: string, name: string) => void;
    onUpdate: (id: string, name: string, description: string | null) => void;
    skill: AiSkill;
    updateAvailable?: boolean;
}

const AiSkillListItem = ({deleteSkill, onDownload, onUpdate, skill, updateAvailable}: AiSkillListItemProps) => {
    const {
        handleClick,
        handleDeleteClick,
        handleDownloadClick,
        handleEditSave,
        isDeletePending,
        setShowDeleteDialog,
        setShowEditDialog,
        setShowVersionHistory,
        showDeleteDialog,
        showEditDialog,
        showVersionHistory,
    } = useAiSkillListItem({deleteSkill, onDownload, onUpdate, skill});

    return (
        <>
            <div
                className="mb-2 flex cursor-pointer items-center justify-between gap-6 rounded border border-border/50 px-2 py-1 hover:bg-surface-neutral-primary-hover"
                onClick={handleClick}
                onKeyDown={handleActivationKeyDown}
                role="button"
                tabIndex={0}
            >
                <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2 text-sm font-semibold">
                        {skill.name}

                        {updateAvailable && <Badge label="Update available" styleType="warning-outline" />}
                    </div>

                    {skill.description && (
                        <div
                            className="mt-1 line-clamp-1 max-w-2xl text-xs text-content-neutral-secondary"
                            title={skill.description}
                        >
                            {skill.description}
                        </div>
                    )}

                    <div
                        className="mt-1 flex min-h-6 items-center"
                        onClick={(event) => event.stopPropagation()}
                        role="presentation"
                    >
                        <AiSkillListItemTagList skillId={skill.id} tags={skill.tags ?? []} />
                    </div>
                </div>

                <div className="flex shrink-0 items-center gap-4">
                    {skill.lastModifiedDate && (
                        <Tooltip>
                            <TooltipTrigger className="text-xs text-content-neutral-secondary">
                                {`Modified at ${new Date(skill.lastModifiedDate).toLocaleDateString()}`}
                            </TooltipTrigger>

                            <TooltipContent>
                                {`Modified at ${new Date(skill.lastModifiedDate).toLocaleDateString()} ${new Date(skill.lastModifiedDate).toLocaleTimeString()}`}
                            </TooltipContent>
                        </Tooltip>
                    )}

                    <DropdownMenu>
                        <DropdownMenuTrigger asChild onClick={(event) => event.stopPropagation()}>
                            <Button
                                icon={<EllipsisVerticalIcon className="size-4 hover:cursor-pointer" />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end" onClick={(event) => event.stopPropagation()}>
                            <DropdownMenuItem icon={<DownloadIcon />} label="Download" onClick={handleDownloadClick} />

                            <DropdownMenuItem
                                icon={<PencilIcon />}
                                label="Edit"
                                onClick={() => setShowEditDialog(true)}
                            />

                            <DropdownMenuItem
                                icon={<HistoryIcon />}
                                label="Version history"
                                onClick={() => setShowVersionHistory(true)}
                            />

                            <DropdownMenuSeparator />

                            <DropdownMenuItem
                                icon={<TrashIcon />}
                                label="Delete"
                                onClick={() => setShowDeleteDialog(true)}
                                variant="destructive"
                            />
                        </DropdownMenuContent>
                    </DropdownMenu>
                </div>
            </div>

            {showDeleteDialog && (
                <AiSkillDeleteAlertDialog
                    isPending={isDeletePending}
                    onClose={() => setShowDeleteDialog(false)}
                    onDelete={handleDeleteClick}
                    skillId={skill.id}
                />
            )}

            {showEditDialog && (
                <AiSkillEditDialog
                    currentDescription={skill.description}
                    currentName={skill.name}
                    onClose={() => setShowEditDialog(false)}
                    onSave={handleEditSave}
                />
            )}

            {showVersionHistory && (
                <AiSkillVersionHistorySheet
                    onClose={() => setShowVersionHistory(false)}
                    skillId={skill.id}
                    skillName={skill.name}
                />
            )}
        </>
    );
};

export default AiSkillListItem;
