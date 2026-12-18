import Button from '@/components/Button/Button';
import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import PageLoader from '@/components/PageLoader';
import Switch from '@/components/Switch/Switch';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import {Skeleton} from '@/components/ui/skeleton';
import useComponentPoliciesInfiniteQuery, {
    COMPONENT_POLICIES_QUERY_KEY,
} from '@/ee/pages/settings/platform/component-policies/hooks/useComponentPoliciesInfiniteQuery';
import ComponentsTabToolbar from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import ListSearchInput from '@/shared/components/list2/ListSearchInput';
import ListTable, {LIST_ROW_CLASS_NAME, ListSkeletonText} from '@/shared/components/list2/ListTable';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import {type ComponentPoliciesQuery, useUpdateComponentPolicyMutation} from '@/shared/middleware/graphql';
import {type InfiniteData, useQueryClient} from '@tanstack/react-query';
import {ChevronDownIcon, ChevronRightIcon} from 'lucide-react';
import {useEffect, useMemo, useRef, useState} from 'react';
import {useDebounce} from 'use-debounce';

import ComponentOperationPolicyList from './ComponentOperationPolicyList';

type ComponentPolicyItemType = ComponentPoliciesQuery['componentPolicies']['content'][number];

const SEARCH_DEBOUNCE_MS = 300;

const ComponentVisibilityTab = () => {
    const [expandedComponentNames, setExpandedComponentNames] = useState<Set<string>>(new Set());
    const [loadMoreElement, setLoadMoreElement] = useState<HTMLLIElement | null>(null);
    const [searchText, setSearchText] = useState('');

    const searchInputRef = useRef<HTMLInputElement>(null);

    const queryClient = useQueryClient();

    const [search] = useDebounce(searchText.trim(), SEARCH_DEBOUNCE_MS);

    const {data, error, fetchNextPage, hasNextPage, isFetchNextPageError, isFetchingNextPage, isLoading} =
        useComponentPoliciesInfiniteQuery(search);

    const updateComponentPolicyMutation = useUpdateComponentPolicyMutation({
        onError: () => {
            void queryClient.invalidateQueries({queryKey: COMPONENT_POLICIES_QUERY_KEY});
        },
        onMutate: async ({enabled, name}: {enabled: boolean; name: string}) => {
            await queryClient.cancelQueries({queryKey: COMPONENT_POLICIES_QUERY_KEY});

            queryClient.setQueriesData<InfiniteData<ComponentPoliciesQuery>>(
                {queryKey: COMPONENT_POLICIES_QUERY_KEY},
                (current) =>
                    current && {
                        ...current,
                        pages: current.pages.map(({componentPolicies}) => ({
                            componentPolicies: {
                                ...componentPolicies,
                                content: componentPolicies.content.map((componentPolicy) =>
                                    componentPolicy.name === name ? {...componentPolicy, enabled} : componentPolicy
                                ),
                            },
                        })),
                    }
            );
        },
    });

    const componentPolicies = useMemo(
        () => (data?.pages ?? []).flatMap((page) => page.componentPolicies.content),
        [data?.pages]
    );

    const componentCount = data?.pages[0]?.componentPolicies.totalElements ?? 0;

    const toggleComponentExpanded = (componentName: string, expanded: boolean) =>
        setExpandedComponentNames((currentExpandedComponentNames) => {
            const nextExpandedComponentNames = new Set(currentExpandedComponentNames);

            if (expanded) {
                nextExpandedComponentNames.add(componentName);
            } else {
                nextExpandedComponentNames.delete(componentName);
            }

            return nextExpandedComponentNames;
        });

    useSlashToSearch(searchInputRef);

    useEffect(() => {
        if (!loadMoreElement || !hasNextPage || isFetchingNextPage || isFetchNextPageError) {
            return;
        }

        const observer = new IntersectionObserver((entries) => {
            if (entries.some((entry) => entry.isIntersecting)) {
                void fetchNextPage();
            }
        });

        observer.observe(loadMoreElement);

        return () => observer.disconnect();
    }, [fetchNextPage, hasNextPage, isFetchNextPageError, isFetchingNextPage, loadMoreElement]);

    return (
        <PageLoader errors={[isFetchNextPageError ? null : error]} loading={isLoading}>
            <ComponentsTabToolbar count={componentCount} countLabel={componentCount === 1 ? 'component' : 'components'}>
                <ListSearchInput
                    onSearchTextChange={setSearchText}
                    searchInputRef={searchInputRef}
                    searchLabel="Search components"
                    searchPlaceholder="Search components"
                    searchText={searchText}
                />
            </ComponentsTabToolbar>

            <ListTable
                columnHeader={null}
                itemCount={componentPolicies.length}
                label="Components"
                listSearchText={search}
                onClearSearch={() => setSearchText('')}
                pluralLabel="components"
            >
                {componentPolicies.map((componentPolicy: ComponentPolicyItemType) => {
                    const expanded = expandedComponentNames.has(componentPolicy.name);

                    return (
                        <li className={LIST_ROW_CLASS_NAME} key={componentPolicy.name}>
                            <Collapsible
                                onOpenChange={(open) => toggleComponentExpanded(componentPolicy.name, open)}
                                open={expanded}
                            >
                                <div className="flex items-center justify-between gap-3 px-4 py-3">
                                    <div className="flex items-center gap-3">
                                        <CollapsibleTrigger
                                            aria-label={`${expanded ? 'Collapse' : 'Expand'} ${componentPolicy.name} operations`}
                                            className="flex-none text-muted-foreground hover:text-foreground"
                                        >
                                            {expanded ? (
                                                <ChevronDownIcon className="size-4" />
                                            ) : (
                                                <ChevronRightIcon className="size-4" />
                                            )}
                                        </CollapsibleTrigger>

                                        {componentPolicy.icon ? (
                                            <LazyLoadSVG className="size-6 flex-none" src={componentPolicy.icon} />
                                        ) : (
                                            <span className="size-6 flex-none rounded bg-muted" />
                                        )}

                                        <div className="flex flex-col">
                                            <span className="text-sm font-semibold">
                                                {componentPolicy.title ?? componentPolicy.name}
                                            </span>

                                            <span className="text-xs text-muted-foreground">
                                                {componentPolicy.description ?? componentPolicy.name}
                                            </span>
                                        </div>
                                    </div>

                                    <Switch
                                        aria-label={componentPolicy.title ?? componentPolicy.name}
                                        checked={componentPolicy.enabled}
                                        onCheckedChange={(checked) =>
                                            updateComponentPolicyMutation.mutate({
                                                enabled: checked,
                                                name: componentPolicy.name,
                                            })
                                        }
                                    />
                                </div>

                                <CollapsibleContent>
                                    {expanded && (
                                        <ComponentOperationPolicyList
                                            componentEnabled={componentPolicy.enabled}
                                            componentName={componentPolicy.name}
                                            componentVersion={componentPolicy.version}
                                        />
                                    )}
                                </CollapsibleContent>
                            </Collapsible>
                        </li>
                    );
                })}

                {hasNextPage && (
                    <li className={LIST_ROW_CLASS_NAME} ref={setLoadMoreElement}>
                        {isFetchNextPageError ? (
                            <div className="flex justify-center px-4 py-3">
                                <Button
                                    label="Load more components"
                                    onClick={() => void fetchNextPage()}
                                    size="sm"
                                    variant="outline"
                                />
                            </div>
                        ) : (
                            <div aria-label="Loading more components" className="flex items-center gap-3 px-4 py-3">
                                <Skeleton className="ml-7 size-6 flex-none" />

                                <ListSkeletonText className="w-48" />
                            </div>
                        )}
                    </li>
                )}
            </ListTable>
        </PageLoader>
    );
};

export default ComponentVisibilityTab;
