import './PropertyMentionsInputEditorSuggestionList.css';

import {EvaluatorFunctionCategory, EvaluatorFunctionDefinition} from '@/shared/middleware/graphql';
import {SuggestionProps} from '@tiptap/suggestion';
import {
    ArrowRightLeftIcon,
    BracesIcon,
    BracketsIcon,
    CalendarClockIcon,
    CaseUpperIcon,
    ChevronRightIcon,
    type LucideIcon,
    WrenchIcon,
} from 'lucide-react';
import {MouseEvent, forwardRef, useMemo, useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {
    formatFunctionCategory,
    formatFunctionPlaceholderSignature,
    formatFunctionSignature,
    groupFunctionOverloads,
    sortFunctionOverloadGroupsByCategory,
} from './functionSuggestionUtils';
import {SuggestionListRefType} from './suggestionPopupRenderer';
import {useSuggestionListNavigation} from './useSuggestionListNavigation';

export type FunctionSuggestionListRefType = SuggestionListRefType;

type FunctionSuggestionListPropsType = SuggestionProps<EvaluatorFunctionDefinition>;

const FUNCTION_CATEGORY_ICONS: Record<EvaluatorFunctionCategory, LucideIcon> = {
    [EvaluatorFunctionCategory.Collection]: BracketsIcon,
    [EvaluatorFunctionCategory.DateTime]: CalendarClockIcon,
    [EvaluatorFunctionCategory.Map]: BracesIcon,
    [EvaluatorFunctionCategory.String]: CaseUpperIcon,
    [EvaluatorFunctionCategory.Type]: ArrowRightLeftIcon,
    [EvaluatorFunctionCategory.Utility]: WrenchIcon,
};

const preventEditorBlur = (event: MouseEvent) => event.preventDefault();

const FunctionSuggestionList = forwardRef<FunctionSuggestionListRefType, FunctionSuggestionListPropsType>(
    ({command, items}, ref) => {
        const [expandedGroupNames, setExpandedGroupNames] = useState<Set<string>>(new Set());

        const listRef = useRef<HTMLUListElement>(null);

        const groups = useMemo(() => sortFunctionOverloadGroupsByCategory(groupFunctionOverloads(items)), [items]);

        const selectItem = (index: number) => {
            const group = groups[index];

            if (group) {
                command(group.overloads[0]);
            }
        };

        const toggleGroup = (groupName: string) =>
            setExpandedGroupNames((previousGroupNames) => {
                const nextGroupNames = new Set(previousGroupNames);

                if (nextGroupNames.has(groupName)) {
                    nextGroupNames.delete(groupName);
                } else {
                    nextGroupNames.add(groupName);
                }

                return nextGroupNames;
            });

        const selectedIndex = useSuggestionListNavigation(groups, ref, selectItem, listRef);

        return (
            <ul className="property-mentions-suggestion-menu max-h-96 w-[28rem]! gap-y-1 overflow-y-auto" ref={listRef}>
                {groups.length ? (
                    groups.map((group, index) => {
                        const [firstOverload] = group.overloads;
                        const hasVariations = group.overloads.length > 1;
                        const isExpanded = hasVariations && expandedGroupNames.has(group.name);
                        const isFirstInCategory =
                            index === 0 || groups[index - 1].overloads[0].category !== firstOverload.category;

                        const CategoryIcon = FUNCTION_CATEGORY_ICONS[firstOverload.category];

                        return (
                            <li key={group.name}>
                                {isFirstInCategory && (
                                    <div
                                        className={twMerge(
                                            'flex items-center gap-1.5 px-1 pb-1 text-xs font-medium tracking-wide text-muted-foreground uppercase',
                                            index > 0 && 'mt-2 border-t border-border pt-2'
                                        )}
                                    >
                                        {CategoryIcon && <CategoryIcon className="size-3.5 shrink-0" />}

                                        {formatFunctionCategory(firstOverload.category)}
                                    </div>
                                )}

                                <div className="relative">
                                    <button
                                        className={twMerge(
                                            'flex-col items-start',
                                            hasVariations && 'pr-28',
                                            index === selectedIndex && 'is-selected'
                                        )}
                                        onClick={() => selectItem(index)}
                                        type="button"
                                    >
                                        <span className="break-normal wrap-break-word">
                                            <span className="text-primary">{group.name}</span>

                                            <span className="font-mono text-xs text-muted-foreground">
                                                {hasVariations
                                                    ? formatFunctionPlaceholderSignature(group.overloads)
                                                    : formatFunctionSignature(firstOverload)}
                                            </span>
                                        </span>

                                        {!isExpanded && (
                                            <span className="mt-1 text-xs break-normal wrap-break-word whitespace-normal text-muted-foreground">
                                                {firstOverload.summary}
                                            </span>
                                        )}
                                    </button>

                                    {hasVariations && (
                                        <button
                                            aria-expanded={isExpanded}
                                            className="absolute top-1 right-1 w-auto! gap-0.5 p-0! text-xs text-muted-foreground hover:bg-transparent! hover:text-foreground"
                                            onClick={() => toggleGroup(group.name)}
                                            onMouseDown={preventEditorBlur}
                                            type="button"
                                        >
                                            {`${group.overloads.length} variations`}

                                            <ChevronRightIcon
                                                className={twMerge(
                                                    'size-3 transition-transform',
                                                    isExpanded && 'rotate-90'
                                                )}
                                            />
                                        </button>
                                    )}
                                </div>

                                {isExpanded && (
                                    <ul className="mt-1 space-y-2 px-1 pb-1 text-xs text-muted-foreground">
                                        {group.overloads.map((overload, overloadIndex) => (
                                            <li
                                                className="border-l border-border pl-2 break-normal wrap-break-word whitespace-normal"
                                                key={`${group.name}-${overloadIndex}`}
                                            >
                                                <span className="block font-mono text-foreground">
                                                    {formatFunctionSignature(overload)}
                                                </span>

                                                {overload.description}
                                            </li>
                                        ))}
                                    </ul>
                                )}
                            </li>
                        );
                    })
                ) : (
                    <span className="text-sm">No functions found.</span>
                )}
            </ul>
        );
    }
);

FunctionSuggestionList.displayName = 'FunctionSuggestionList';

export default FunctionSuggestionList;
