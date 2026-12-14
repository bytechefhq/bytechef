import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import ComponentRuleDialog from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleDialog';
import {type ComponentRuleItemType} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import ObserveModeNotice from '@/ee/pages/settings/automation/ai/rules/components/ObserveModeNotice';
import ListTable, {ListTableSkeleton} from '@/shared/components/list2/ListTable';
import ListToolbar, {LIST_BODY_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {parseListFilter} from '@/shared/components/list2/listSort';
import {useListControls} from '@/shared/components/list2/useListControls';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {useComponentRuleSettingsQuery, useComponentRulesQuery} from '@/shared/middleware/graphql';
import {ShieldCheckIcon} from 'lucide-react';
import {type ReactNode, useMemo, useState} from 'react';

import ComponentRuleListColumnHeader, {ComponentRuleSkeletonRow} from './components/ComponentRuleListColumnHeader';
import ComponentRuleRow2 from './components/ComponentRuleRow2';
import ComponentRuleSettingsDialog from './components/ComponentRuleSettingsDialog';
import {
    COMPONENT_RULE_ROW_GRID_CLASS_NAME,
    COMPONENT_RULE_SORT_KEYS,
    COMPONENT_RULE_SORT_KEY_LABELS,
    COMPONENT_RULE_STATUS_FILTERS,
    COMPONENT_RULE_STATUS_FILTER_LABELS,
    type ComponentRuleStatusFilterType,
    DEFAULT_COMPONENT_RULE_SORT,
    DEFAULT_COMPONENT_RULE_SORT_DIRECTIONS,
    compareComponentRules,
    getComponentRuleSortDirectionLabel,
    matchesComponentRuleSearch,
    matchesComponentRuleStatusFilter,
} from './components/componentRuleRowGrid';

const EMPTY_COMPONENT_RULES: ComponentRuleItemType[] = [];

interface ComponentRules2Props {
    workspaceId?: string;
    workspaceSelect?: ReactNode;
}

const ComponentRules2 = ({workspaceId, workspaceSelect}: ComponentRules2Props) => {
    const [dialogOpen, setDialogOpen] = useState(false);
    const [editedComponentRule, setEditedComponentRule] = useState<ComponentRuleItemType | undefined>(undefined);

    const {data, error, isLoading} = useComponentRulesQuery(
        {componentName: undefined, workspaceId},
        {enabled: workspaceId !== undefined}
    );
    const {data: componentRuleSettingsData} = useComponentRuleSettingsQuery(
        {workspaceId},
        {enabled: workspaceId !== undefined}
    );

    const componentRules = data?.componentRules ?? EMPTY_COMPONENT_RULES;

    const {searchParams, updateListSearchParams} = useListSearchParams(componentRules.length);

    const statusFilter = parseListFilter<ComponentRuleStatusFilterType>(
        searchParams.get('status'),
        COMPONENT_RULE_STATUS_FILTERS,
        'all'
    );

    const statusFilteredComponentRules = useMemo(
        () => componentRules.filter((componentRule) => matchesComponentRuleStatusFilter(componentRule, statusFilter)),
        [componentRules, statusFilter]
    );

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems,
    } = useListControls({
        compareItems: compareComponentRules,
        defaultSort: DEFAULT_COMPONENT_RULE_SORT,
        defaultSortDirections: DEFAULT_COMPONENT_RULE_SORT_DIRECTIONS,
        items: statusFilteredComponentRules,
        matchesSearch: matchesComponentRuleSearch,
        sortKeys: COMPONENT_RULE_SORT_KEYS,
    });

    const enabledCount = componentRules.filter((componentRule) => componentRule.enabled).length;

    const statusCounts: Record<ComponentRuleStatusFilterType, number> = {
        all: componentRules.length,
        disabled: componentRules.length - enabledCount,
        enabled: enabledCount,
    };

    const isFirstRun = !isLoading && !error && componentRules.length === 0;
    const showList = !isLoading && !error && componentRules.length > 0;

    const observeModeNotice = componentRuleSettingsData?.componentRuleSettings?.observeMode ? (
        <ObserveModeNotice />
    ) : undefined;

    const handleAddClick = () => {
        setEditedComponentRule(undefined);
        setDialogOpen(true);
    };

    const handleEdit = (componentRule: ComponentRuleItemType) => {
        setEditedComponentRule(componentRule);
        setDialogOpen(true);
    };

    const handleStatusFilterChange = (filter: ComponentRuleStatusFilterType) =>
        updateListSearchParams({status: filter === 'all' ? undefined : filter});

    const handleClearSearch = () => {
        handleSearchTextChange('');

        updateListSearchParams({status: undefined});
    };

    let content = null;

    if (isLoading) {
        content = (
            <ListTableSkeleton
                columnHeader={<ComponentRuleListColumnHeader />}
                label="Loading agent rules"
                renderSkeletonRow={() => <ComponentRuleSkeletonRow />}
                rowGridClassName={COMPONENT_RULE_ROW_GRID_CLASS_NAME}
            />
        );
    } else if (isFirstRun) {
        content = (
            <div className="flex size-full flex-col">
                {observeModeNotice && <div className={LIST_BODY_CLASS_NAME}>{observeModeNotice}</div>}

                <EmptyState
                    actions={<Button label="New Rule" onClick={handleAddClick} />}
                    description="A rule checks the input of a tool call and blocks it, tags it, or asks for an approval first."
                    icon={<ShieldCheckIcon />}
                    title="No Agent Rules"
                />
            </div>
        );
    } else if (showList) {
        content = (
            <ListTable
                columnHeader={<ComponentRuleListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />}
                itemCount={visibleItems.length}
                label="Agent rules"
                listSearchText={listSearchText}
                onClearSearch={handleClearSearch}
                pluralLabel="agent rules"
                top={observeModeNotice}
            >
                {visibleItems.map((componentRule) => (
                    <ComponentRuleRow2
                        componentRule={componentRule}
                        key={componentRule.id}
                        onEdit={handleEdit}
                        workspaceId={workspaceId}
                    />
                ))}
            </ListTable>
        );
    }

    const visibleCount = statusFilteredComponentRules.length;

    return (
        <PageLoader errors={[error]} loading={false}>
            <div className="flex flex-wrap items-center justify-between gap-2 px-6 pb-2">
                <div className="flex items-center gap-3">
                    {workspaceSelect}

                    {showList && (
                        <span
                            aria-label={`${visibleCount} ${visibleCount === 1 ? 'agent rule' : 'agent rules'}`}
                            className="text-sm font-medium text-content-neutral-secondary tabular-nums"
                        >
                            {visibleCount}
                        </span>
                    )}
                </div>

                <div className="flex items-center gap-2">
                    {showList && (
                        <ListToolbar
                            counts={statusCounts}
                            defaultSortDirections={DEFAULT_COMPONENT_RULE_SORT_DIRECTIONS}
                            filterLabels={COMPONENT_RULE_STATUS_FILTER_LABELS}
                            filters={COMPONENT_RULE_STATUS_FILTERS}
                            onFilterChange={handleStatusFilterChange}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search agent rules"
                            searchPlaceholder="Search agent rules"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getComponentRuleSortDirectionLabel}
                            sortKeyLabels={COMPONENT_RULE_SORT_KEY_LABELS}
                            sortKeys={COMPONENT_RULE_SORT_KEYS}
                            statusFilter={statusFilter}
                        />
                    )}

                    <ComponentRuleSettingsDialog workspaceId={workspaceId} />

                    {showList && <Button label="New Rule" onClick={handleAddClick} />}
                </div>
            </div>

            {content}

            <ComponentRuleDialog
                componentRule={editedComponentRule}
                onOpenChange={setDialogOpen}
                open={dialogOpen}
                workspaceId={workspaceId}
            />
        </PageLoader>
    );
};

export default ComponentRules2;
