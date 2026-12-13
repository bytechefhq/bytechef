import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AiSkillComposer from '@/pages/automation/ai/skills/components/AiSkillComposer';
import AiSkillsCreateDropdown from '@/pages/automation/ai/skills/components/AiSkillsCreateDropdown';
import AiSkillsEmptyState from '@/pages/automation/ai/skills/components/AiSkillsEmptyState';
import useAiSkills from '@/pages/automation/ai/skills/hooks/useAiSkills';
import useAiSkillsList from '@/pages/automation/ai/skills/hooks/useAiSkillsList';
import useAiSkillsPanel from '@/pages/automation/ai/skills/hooks/useAiSkillsPanel';
import useAiSkillsTagFilterGroups from '@/pages/automation/ai/skills/hooks/useAiSkillsTagFilterGroups';
import {useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import FilterBadges from '@/shared/components/filters/FilterBadges';
import FilterMenu, {hasActiveFilters} from '@/shared/components/filters/FilterMenu';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListTable from '@/shared/components/list2/ListTable';
import ListToolbar, {LIST_BODY_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {useListControls} from '@/shared/components/list2/useListControls';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    AI_SKILLS_SETTINGS_PATH,
    AI_SKILL_COMPOSER_SETTINGS_PATH,
    toRedesignedSettingsPath,
} from '@/shared/navigation/settingsPaths';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {AlertTriangleIcon, ArrowLeftIcon, MessageSquareXIcon} from 'lucide-react';
import {useMemo} from 'react';
import {Navigate, useMatch, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import AiSkillListSkeleton, {AiSkillListColumnHeader} from './components/AiSkillListSkeleton';
import AiSkillRow2 from './components/AiSkillRow2';
import {
    AI_SKILL_SORT_KEYS,
    AI_SKILL_SORT_KEY_LABELS,
    DEFAULT_AI_SKILL_SORT,
    DEFAULT_AI_SKILL_SORT_DIRECTIONS,
    compareAiSkills,
    getAiSkillSortDirectionLabel,
    matchesAiSkillSearch,
} from './components/aiSkillRowGrid';

const AI_SKILL_COMPOSER2_SETTINGS_PATH = toRedesignedSettingsPath(AI_SKILL_COMPOSER_SETTINGS_PATH);

const COMPOSER_MAX_WIDTH_CLASS_NAME = 'mx-auto max-w-5xl';

const handleCleanComposerMessages = () => {
    const {generateConversationId, resetMessages} = useCopilotStore.getState();

    resetMessages();
    generateConversationId();
};

const AiSkills2 = () => {
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const {handleBack} = useAiSkills();

    const composerMatch = useMatch(AI_SKILL_COMPOSER2_SETTINGS_PATH);

    const isComposerView = composerMatch != null;

    const {isError, isLoading, skills} = useAiSkillsPanel({enabled: !isComposerView});

    const {deleteSkill, handleDownloadSkill, updateSkill} = useAiSkillsList(skills);

    const tagFilterGroups = useAiSkillsTagFilterGroups();

    const [searchParams] = useSearchParams();

    const tagId = searchParams.get('tagId');

    const taggedSkills = useMemo(
        () => skills.filter((skill) => !tagId || (skill.tags ?? []).some((tag) => String(tag.id) === tagId)),
        [skills, tagId]
    );

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems: visibleSkills,
    } = useListControls({
        compareItems: compareAiSkills,
        defaultSort: DEFAULT_AI_SKILL_SORT,
        defaultSortDirections: DEFAULT_AI_SKILL_SORT_DIRECTIONS,
        items: taggedSkills,
        matchesSearch: matchesAiSkillSearch,
        sortKeys: AI_SKILL_SORT_KEYS,
    });

    const filtersActive = hasActiveFilters(tagFilterGroups);

    const isFirstRun = !isLoading && !isError && skills.length === 0;

    if (isComposerView && !copilotEnabled) {
        return <Navigate replace to={AI_SKILLS_SETTINGS_PATH} />;
    }

    if (isComposerView) {
        return (
            <LayoutContainer
                header={
                    <Header
                        centerTitle
                        className={COMPOSER_MAX_WIDTH_CLASS_NAME}
                        description="Describe a skill and refine it with Copilot."
                        position="main"
                        right={
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <Button
                                        aria-label="Clean messages"
                                        icon={<MessageSquareXIcon />}
                                        onClick={handleCleanComposerMessages}
                                        size="icon"
                                        variant="ghost"
                                    />
                                </TooltipTrigger>

                                <TooltipContent>Clean messages</TooltipContent>
                            </Tooltip>
                        }
                        title={
                            <div className="flex items-center gap-2">
                                <Button
                                    aria-label="Back to skills"
                                    icon={<ArrowLeftIcon />}
                                    onClick={handleBack}
                                    size="icon"
                                    variant="ghost"
                                />

                                <h1 className="font-semibold">Create Skill With AI</h1>
                            </div>
                        }
                    />
                }
                leftSidebarOpen={false}
            >
                <div
                    className={twMerge(
                        LIST_BODY_CLASS_NAME,
                        COMPOSER_MAX_WIDTH_CLASS_NAME,
                        'min-h-0 flex-1 self-stretch pb-4'
                    )}
                >
                    <AiSkillComposer hidePanelHeader panelClassName="max-w-none" />
                </div>
            </LayoutContainer>
        );
    }

    let header = (
        <Header
            centerTitle
            description="Reusable instructions any AI agent can load."
            position="main"
            right={
                <div className="flex items-center gap-2">
                    {!isFirstRun && <FilterMenu groups={tagFilterGroups} title="Filter Skills" />}

                    {!isFirstRun && (
                        <ListToolbar
                            counts={{all: taggedSkills.length}}
                            defaultSortDirections={DEFAULT_AI_SKILL_SORT_DIRECTIONS}
                            filterLabels={{all: 'All'}}
                            filters={['all']}
                            onFilterChange={() => undefined}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search skills"
                            searchPlaceholder="Search skills"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getAiSkillSortDirectionLabel}
                            sortKeyLabels={AI_SKILL_SORT_KEY_LABELS}
                            sortKeys={AI_SKILL_SORT_KEYS}
                            statusFilter="all"
                        />
                    )}

                    <AiSkillsCreateDropdown />
                </div>
            }
            title={
                <ListPageTitle
                    count={isFirstRun ? undefined : taggedSkills.length}
                    plural="skills"
                    singular="skill"
                    title="AI Skills"
                />
            }
        />
    );

    if (isLoading) {
        header = <ListHeaderSkeleton />;
    }

    let content = (
        <ListTable
            columnHeader={<AiSkillListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />}
            itemCount={visibleSkills.length}
            label="Skills"
            listSearchText={listSearchText}
            onClearSearch={() => handleSearchTextChange('')}
            pluralLabel="skills"
            top={
                filtersActive && (
                    <div className="flex flex-wrap items-center gap-2">
                        <FilterBadges groups={tagFilterGroups} />
                    </div>
                )
            }
        >
            {visibleSkills.map((skill) => (
                <AiSkillRow2
                    deleteSkill={deleteSkill}
                    key={skill.id}
                    onDownload={handleDownloadSkill}
                    onUpdate={updateSkill}
                    skill={skill}
                />
            ))}
        </ListTable>
    );

    if (isLoading) {
        content = <AiSkillListSkeleton />;
    } else if (isError) {
        content = (
            <div className="flex flex-1 flex-col items-center justify-center gap-2 text-sm text-content-neutral-secondary">
                <AlertTriangleIcon className="size-6 text-content-destructive" />

                <span>Failed to load skills. Please try again.</span>
            </div>
        );
    } else if (isFirstRun) {
        content = <AiSkillsEmptyState />;
    }

    return (
        <LayoutContainer header={header} leftSidebarOpen={false}>
            {content}
        </LayoutContainer>
    );
};

export default AiSkills2;
