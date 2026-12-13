import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {AiSkill} from '@/shared/middleware/graphql';

export type AiSkillSortKeyType = 'modified' | 'name';

export const AI_SKILL_SORT_KEYS: AiSkillSortKeyType[] = ['name', 'modified'];

export const AI_SKILL_SORT_KEY_LABELS: Record<AiSkillSortKeyType, string> = {
    modified: 'Modified',
    name: 'Name',
};

export const DEFAULT_AI_SKILL_SORT_DIRECTIONS: Record<AiSkillSortKeyType, SortDirectionType> = {
    modified: 'desc',
    name: 'asc',
};

export const DEFAULT_AI_SKILL_SORT: ListSortI<AiSkillSortKeyType> = {direction: 'asc', key: 'name'};

export const getAiSkillSortDirectionLabel = (key: AiSkillSortKeyType, direction: SortDirectionType) => {
    if (key === 'modified') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

const toDate = (value: unknown) => (value ? new Date(value as string) : undefined);

export const compareAiSkills = (firstSkill: AiSkill, secondSkill: AiSkill, sort: ListSortI<AiSkillSortKeyType>) => {
    if (sort.key === 'modified') {
        return compareOptionalDates(
            toDate(firstSkill.lastModifiedDate),
            toDate(secondSkill.lastModifiedDate),
            sort.direction
        );
    }

    return (sort.direction === 'asc' ? 1 : -1) * nameCollator.compare(firstSkill.name, secondSkill.name);
};

export const matchesAiSkillSearch = (skill: AiSkill, normalizedSearchText: string) =>
    skill.name.toLowerCase().includes(normalizedSearchText) ||
    (skill.description ?? '').toLowerCase().includes(normalizedSearchText);

export const AI_SKILL_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"tags_date_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_14rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"name_tags_date_menu"]',
].join(' ');

export const AI_SKILL_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] flex min-w-0 flex-col',
    tags: '[grid-area:tags] flex min-w-0',
};
