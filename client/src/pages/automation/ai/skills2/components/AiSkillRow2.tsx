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
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {AiSkill} from '@/shared/middleware/graphql';
import {format} from 'date-fns';
import {DownloadIcon, EllipsisVerticalIcon, HistoryIcon, PencilIcon, Trash2Icon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {AI_SKILL_ROW_AREA_CLASS_NAMES, AI_SKILL_ROW_GRID_CLASS_NAME} from './aiSkillRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]', 'textarea'];

interface AiSkillRow2Props {
    deleteSkill: (id: string) => Promise<void>;
    onDownload: (id: string, name: string) => void;
    onUpdate: (id: string, name: string, description: string | null) => void;
    skill: AiSkill;
}

const AiSkillRow2 = ({deleteSkill, onDownload, onUpdate, skill}: AiSkillRow2Props) => {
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

    const modifiedDate = skill.lastModifiedDate ? new Date(skill.lastModifiedDate) : undefined;

    return (
        <li className={LIST_ROW_CLASS_NAME} data-skill-id={skill.id} {...listRowAttributes(`ai-skill-${skill.id}`)}>
            <div
                className={twMerge(
                    AI_SKILL_ROW_GRID_CLASS_NAME,
                    LIST_ROW_CONTENT_CLASS_NAME,
                    LIST_ROW_HOVER_CLASS_NAME
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        handleClick();
                    }
                }}
                role="presentation"
            >
                <div className={AI_SKILL_ROW_AREA_CLASS_NAMES.name}>
                    <button className={LIST_ROW_NAME_BUTTON_CLASS_NAME} onClick={handleClick} type="button">
                        {skill.name}
                    </button>

                    {skill.description && (
                        <span className="truncate text-xs text-content-neutral-secondary" title={skill.description}>
                            {skill.description}
                        </span>
                    )}
                </div>

                <div className={AI_SKILL_ROW_AREA_CLASS_NAMES.tags} data-interactive>
                    <AiSkillListItemTagList skillId={skill.id} tags={skill.tags ?? []} />
                </div>

                <div className={AI_SKILL_ROW_AREA_CLASS_NAMES.date}>
                    {modifiedDate ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span
                                    className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                    data-interactive
                                >
                                    <span className="sr-only">Modified </span>

                                    {format(modifiedDate, 'MMM d, yyyy')}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>{`Modified ${format(modifiedDate, "MMM d, yyyy 'at' h:mm a")}`}</TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-sm text-content-neutral-secondary">-</span>
                    )}
                </div>

                <div className={AI_SKILL_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                aria-label={`More actions for ${skill.name}`}
                                icon={<EllipsisVerticalIcon />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end">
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
                                icon={<Trash2Icon />}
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
        </li>
    );
};

export default AiSkillRow2;
