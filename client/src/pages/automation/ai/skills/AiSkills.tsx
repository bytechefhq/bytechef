import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Input} from '@/components/Input/Input';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AiSkillsPanel from '@/pages/automation/ai/skills/AiSkillsPanel';
import AiSkillComposer from '@/pages/automation/ai/skills/components/AiSkillComposer';
import AiSkillsCreateDropdown from '@/pages/automation/ai/skills/components/AiSkillsCreateDropdown';
import useAiSkills from '@/pages/automation/ai/skills/hooks/useAiSkills';
import useAiSkillsTagFilterGroups from '@/pages/automation/ai/skills/hooks/useAiSkillsTagFilterGroups';
import useAiSkillDetailToolbarStore from '@/pages/automation/ai/skills/stores/useAiSkillDetailToolbarStore';
import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import FilterBadges from '@/shared/components/filters/FilterBadges';
import FilterMenu, {hasActiveFilters} from '@/shared/components/filters/FilterMenu';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {AI_SKILLS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {
    ArrowLeftIcon,
    CodeIcon,
    DownloadIcon,
    EyeIcon,
    MoreVerticalIcon,
    SaveIcon,
    SearchIcon,
    SparklesIcon,
    Trash2Icon,
} from 'lucide-react';
import {Navigate} from 'react-router-dom';
import {useShallow} from 'zustand/react/shallow';

const AiSkills = () => {
    const searchQuery = useAiSkillsStore((state) => state.searchQuery);
    const setSearchQuery = useAiSkillsStore((state) => state.setSearchQuery);

    const {canManage, canSave, canToggleView, handlers, isSaving, viewMode} = useAiSkillDetailToolbarStore(
        useShallow((state) => ({
            canManage: state.canManage,
            canSave: state.canSave,
            canToggleView: state.canToggleView,
            handlers: state.handlers,
            isSaving: state.isSaving,
            viewMode: state.viewMode,
        }))
    );

    const setViewMode = useAiSkillDetailToolbarStore((state) => state.setViewMode);

    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const {handleBack, headerTitle, isComposerView, isDetailView, showSearchAndCreate, showToolbar} = useAiSkills();

    const tagFilterGroups = useAiSkillsTagFilterGroups();

    let toolbarRight: React.ReactNode = undefined;

    if (showToolbar) {
        toolbarRight = (
            <div className="flex items-center gap-1">
                {showSearchAndCreate && (
                    <div className="relative">
                        <SearchIcon className="absolute top-1/2 left-3 size-4 -translate-y-1/2 text-content-neutral-tertiary" />

                        <Input
                            className="w-64 pl-9"
                            onChange={(event) => setSearchQuery(event.target.value)}
                            placeholder="Search skills..."
                            value={searchQuery}
                        />
                    </div>
                )}

                {showSearchAndCreate && <FilterMenu groups={tagFilterGroups} title="Filter Skills" />}

                {showSearchAndCreate && <AiSkillsCreateDropdown />}
            </div>
        );
    } else if (isDetailView && handlers) {
        const inSourceMode = viewMode === 'source';

        toolbarRight = (
            <div className="flex items-center gap-1">
                {canToggleView && (
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <Button
                                aria-label={inSourceMode ? 'Show preview' : 'Show source'}
                                icon={inSourceMode ? <EyeIcon className="size-4" /> : <CodeIcon className="size-4" />}
                                onClick={() => setViewMode(inSourceMode ? 'preview' : 'source')}
                                size="icon"
                                variant="ghost"
                            />
                        </TooltipTrigger>

                        <TooltipContent>{inSourceMode ? 'Show preview' : 'Show source'}</TooltipContent>
                    </Tooltip>
                )}

                {canManage && (
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <Button
                                disabled={!canSave || isSaving}
                                icon={<SaveIcon className="size-4" />}
                                onClick={handlers.onSave}
                                size="icon"
                                variant="ghost"
                            />
                        </TooltipTrigger>

                        <TooltipContent>Save changes</TooltipContent>
                    </Tooltip>
                )}

                {copilotEnabled && (
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <Button
                                className="relative [&_svg]:size-5"
                                icon={
                                    <>
                                        <SparklesIcon />

                                        <CopilotBetaTag />
                                    </>
                                }
                                onClick={handlers.onCopilot}
                                size="icon"
                                variant="ghost"
                            />
                        </TooltipTrigger>

                        <TooltipContent>Open Copilot panel (Beta)</TooltipContent>
                    </Tooltip>
                )}

                <DropdownMenu>
                    <DropdownMenuTrigger asChild>
                        <Button
                            aria-label="More actions"
                            icon={<MoreVerticalIcon className="size-4" />}
                            size="icon"
                            variant="ghost"
                        />
                    </DropdownMenuTrigger>

                    <DropdownMenuContent align="end">
                        <DropdownMenuItem
                            icon={<DownloadIcon />}
                            label="Download Skill"
                            onClick={handlers.onDownload}
                        />

                        {canManage && (
                            <>
                                <DropdownMenuSeparator />

                                <DropdownMenuItem
                                    icon={<Trash2Icon />}
                                    label="Delete Skill"
                                    onClick={handlers.onDelete}
                                    variant="destructive"
                                />
                            </>
                        )}
                    </DropdownMenuContent>
                </DropdownMenu>
            </div>
        );
    }

    // The detail view used to keep a skills-list sidebar for switching between skills. Inside Settings the
    // only sidebar on screen is the settings nav, so the way back to the list is an explicit control instead
    // — the CustomComponentDetail idiom, which solves the same problem one settings entry over.
    const headerTitleContent =
        isComposerView || isDetailView ? (
            <div className="flex items-center gap-2">
                <Button
                    aria-label="Back to skills"
                    icon={<ArrowLeftIcon className="size-5" />}
                    onClick={handleBack}
                    size="icon"
                    variant="ghost"
                />

                <span>{headerTitle}</span>
            </div>
        ) : (
            headerTitle
        );

    let headerDescription: string | undefined = 'Reusable instructions any AI agent can load.';

    if (isComposerView) {
        headerDescription = 'Describe the skill and refine it with Copilot. It opens here once Copilot saves it.';
    } else if (isDetailView) {
        headerDescription = undefined;
    }

    if (isComposerView && !copilotEnabled) {
        return <Navigate replace to={AI_SKILLS_SETTINGS_PATH} />;
    }

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle
                    description={headerDescription}
                    position="main"
                    right={toolbarRight}
                    title={headerTitleContent}
                />
            }
            leftSidebarOpen={false}
        >
            <div className="flex min-h-0 w-full flex-col p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
                {showToolbar && showSearchAndCreate && hasActiveFilters(tagFilterGroups) && (
                    <div className="flex flex-wrap items-center gap-2 pt-0 pb-4">
                        <FilterBadges groups={tagFilterGroups} />
                    </div>
                )}

                {isComposerView ? <AiSkillComposer /> : <AiSkillsPanel />}
            </div>
        </LayoutContainer>
    );
};

export default AiSkills;
