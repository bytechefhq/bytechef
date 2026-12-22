import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import {Skeleton} from '@/components/ui/skeleton';
import OrganizationTemplatesSection from '@/ee/pages/automation/templates/components/OrganizationTemplatesSection';
import {useOrganizationTemplates} from '@/ee/pages/automation/templates/hooks/useOrganizationTemplates';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {getTemplateCategoryLabel} from '@/pages/automation/templates/constants/templateCategories';
import {useTemplatesEnabled} from '@/pages/automation/templates/hooks/useTemplatesEnabled';
import {useTemplatesFilters} from '@/pages/automation/templates/hooks/useTemplatesFilters';
import ProjectTemplateCard from '@/pages/automation/templates/project-templates/components/ProjectTemplateCard';
import ProjectTemplateFeaturedCard from '@/pages/automation/templates/project-templates/components/ProjectTemplateFeaturedCard';
import ProjectTemplatesCategories from '@/pages/automation/templates/project-templates/components/ProjectTemplatesCategories';
import ProjectTemplatesHeader from '@/pages/automation/templates/project-templates/components/ProjectTemplatesHeader';
import {
    CategorizedTemplateType,
    GalleryProjectTemplateI,
    getGalleryCategories,
    matchesTemplateQuery,
    toGalleryProjectTemplate,
} from '@/pages/automation/templates/project-templates/utils/projectTemplateGallery';
import EEVersion from '@/shared/edition/EEVersion';
import {OrganizationTemplateType, usePreBuiltProjectTemplatesQuery} from '@/shared/middleware/graphql';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {CircleAlertIcon, LayoutTemplateIcon, Loader2Icon, RefreshCwIcon, SearchIcon} from 'lucide-react';
import {useEffect, useId, useMemo, useRef, useState} from 'react';
import {Link, useLocation, useNavigate} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {useDebouncedCallback} from 'use-debounce';

const PROJECTS_PATH = '/automation/projects';

const templatesLabel = (count: number) => (count === 1 ? '1 template' : `${count} templates`);

const toCategorizedTemplate = ({categories}: {categories: string[]}): CategorizedTemplateType => ({
    categoryIds: categories,
    categoryLabels: categories.map(getTemplateCategoryLabel),
});

interface NoResultsCopyI {
    message: string;
    title: string;
}

const getNoResultsCopy = (query: string, categoryLabel?: string, matchesInOtherCategories = 0): NoResultsCopyI => {
    if (matchesInOtherCategories > 0) {
        const verb = matchesInOtherCategories === 1 ? 'matches' : 'match';

        return {
            message: `${templatesLabel(matchesInOtherCategories)} in other categories ${verb}.`,
            title: `No templates in ${categoryLabel} match “${query}”`,
        };
    }

    const message = 'Search looks at template names, descriptions, categories and the apps they use.';

    if (categoryLabel && query) {
        return {message, title: `No templates in ${categoryLabel} match “${query}”`};
    }

    if (query) {
        return {message, title: `No project templates match “${query}”`};
    }

    return {message, title: `No templates in ${categoryLabel ?? 'this category'}`};
};

const ProjectTemplates = () => {
    const resultsRef = useRef<HTMLElement>(null);
    const searchInputRef = useRef<HTMLInputElement>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const environments = useEnvironmentStore((state) => state.environments);

    const {catalogEnabled} = useTemplatesEnabled();
    const {category, query = '', setCategory, setQuery} = useTemplatesFilters();

    // The search box keeps its own text and writes it to the URL after a pause: a box driven straight from the URL
    // loses the cursor position, because the router applies URL changes in a transition.
    const [searchText, setSearchText] = useState(query);

    const lastWrittenQueryRef = useRef(query);
    const {search: locationSearch} = useLocation();
    const navigate = useNavigate();
    const featuredHeadingId = useId();
    const allTemplatesHeadingId = useId();

    // The catalog is small, so it loads once and is searched and filtered here: that lets categories come from the
    // templates themselves and lets search match the apps a template uses.
    const {
        data: {preBuiltProjectTemplates} = {},
        error,
        isError,
        isFetching,
        isLoading,
        refetch,
    } = usePreBuiltProjectTemplatesQuery(undefined, {enabled: catalogEnabled, retry: 1});

    const {
        allOrganizationTemplates,
        isEnterpriseEdition,
        isError: isOrganizationTemplatesError,
        isLoading: isOrganizationTemplatesLoading,
        organizationTemplates,
        searchMatches: organizationSearchMatches,
    } = useOrganizationTemplates({category, query: searchText, type: OrganizationTemplateType.Project});

    const {data: workspaceProjects} = useGetWorkspaceProjectsQuery({id: currentWorkspaceId!}, !!currentWorkspaceId);

    // Connection status only matters when some template requires a connection.
    const needsConnection = !!preBuiltProjectTemplates?.some((template) =>
        template.components.some((workflowComponents) =>
            workflowComponents.value.some((component) => component?.connection?.authorizationRequired)
        )
    );

    const {data: workspaceConnections} = useGetWorkspaceConnectionsQuery(
        {environmentId: currentEnvironmentId, id: currentWorkspaceId!},
        !!currentWorkspaceId && needsConnection
    );

    const templates = useMemo(
        () =>
            isError
                ? []
                : (preBuiltProjectTemplates ?? []).filter((template) => template.id).map(toGalleryProjectTemplate),
        [isError, preBuiltProjectTemplates]
    );

    const searchMatches = useMemo(
        () => templates.filter((template) => matchesTemplateQuery(template, searchText)),
        [templates, searchText]
    );

    const categories = useMemo(() => {
        const galleryCategories = getGalleryCategories(
            [...templates, ...allOrganizationTemplates.map(toCategorizedTemplate)],
            [...searchMatches, ...organizationSearchMatches.map(toCategorizedTemplate)]
        );

        if (isEnterpriseEdition && category && !galleryCategories.some(({id}) => id === category)) {
            galleryCategories.push({count: 0, id: category, label: getTemplateCategoryLabel(category)});
        }

        return galleryCategories;
    }, [allOrganizationTemplates, category, isEnterpriseEdition, organizationSearchMatches, searchMatches, templates]);

    const projectCountsByName = useMemo(() => {
        const counts = new Map<string, number>();

        workspaceProjects?.forEach((project) => counts.set(project.name, (counts.get(project.name) ?? 0) + 1));

        return counts;
    }, [workspaceProjects]);

    const connectionCountsByComponentName = useMemo(() => {
        const counts = new Map<string, number>();

        workspaceConnections?.forEach((connection) =>
            counts.set(connection.componentName, (counts.get(connection.componentName) ?? 0) + 1)
        );

        return counts;
    }, [workspaceConnections]);

    const environmentName = environments.find((environment) => environment.id === currentEnvironmentId)?.name;

    const getMissingConnectionCount = (template: GalleryProjectTemplateI) =>
        workspaceConnections
            ? template.requiredConnections.filter(
                  (requiredConnection) => !connectionCountsByComponentName.get(requiredConnection.componentName)
              ).length
            : undefined;

    const templateCount = templates.length + allOrganizationTemplates.length;
    const searchMatchCount = searchMatches.length + organizationSearchMatches.length;

    const categoriesSelectable =
        categories.length > 1 ||
        (categories.length > 0 && (allOrganizationTemplates.length > 0 || (isEnterpriseEdition && !!category)));

    const activeCategory = categoriesSelectable
        ? categories.find((galleryCategory) => galleryCategory.id === category)
        : undefined;

    const results = activeCategory
        ? searchMatches.filter((template) => template.categoryIds.includes(activeCategory.id))
        : searchMatches;

    const resultCount = results.length + organizationTemplates.length;

    // Matches the selected category hides: say so instead of claiming nothing matches.
    const matchesInOtherCategories = activeCategory && searchText && resultCount === 0 ? searchMatchCount : 0;

    const filtered = !!searchText || !!activeCategory;

    // Featured templates lead the page while browsing; once filtering, every match is an ordinary result.
    const featuredTemplates = filtered ? [] : results.filter((template) => template.featured);
    const gridTemplates = filtered ? results : results.filter((template) => !template.featured);

    const listsLoading = isLoading || isOrganizationTemplatesLoading;
    const listsLoaded = !listsLoading && !isError && !isOrganizationTemplatesError;

    let countLabel: string | undefined;

    if (listsLoaded && (catalogEnabled || templateCount > 0)) {
        countLabel = filtered ? `${resultCount} of ${templatesLabel(templateCount)}` : templatesLabel(templateCount);
    }

    const noResultsCopy = getNoResultsCopy(searchText, activeCategory?.label, matchesInOtherCategories);

    const writeQuery = useDebouncedCallback((value: string) => {
        lastWrittenQueryRef.current = value;

        setQuery(value || undefined);
    }, 250);

    const handleSearchTextChange = (value: string) => {
        setSearchText(value);

        writeQuery(value);
    };

    const clearQuery = () => {
        writeQuery.cancel();

        setSearchText('');

        lastWrittenQueryRef.current = '';

        setQuery(undefined);

        searchInputRef.current?.focus();
    };

    const searchAllCategories = () => {
        setCategory(undefined);

        searchInputRef.current?.focus();
    };

    const openOnlyResult = () => {
        if (listsLoading || resultCount !== 1) {
            return;
        }

        const templatePath = results.length === 1 ? results[0].id : `organization/${organizationTemplates[0].uuid}`;

        void navigate(templatePath, {state: {templatesSearch: locationSearch}});
    };

    const focusFirstResult = () => {
        if (resultCount > 0) {
            resultsRef.current?.querySelector<HTMLAnchorElement>('a[href]')?.focus();
        }
    };

    let liveMessage = '';

    if (!listsLoading && resultCount > 0) {
        liveMessage = `${templatesLabel(resultCount)} shown`;
    } else if (listsLoaded && templateCount > 0) {
        liveMessage = 'No project templates match';
    }

    const showCatalogTemplates = !isLoading && !isError && templates.length > 0;
    const showSkeletons =
        isLoading || (catalogEnabled && !isError && templates.length === 0 && isOrganizationTemplatesLoading);

    const showSearch =
        (catalogEnabled && !isError && (isLoading || templates.length > 0)) ||
        allOrganizationTemplates.length > 0 ||
        (isEnterpriseEdition && (!!searchText || !!category || (!catalogEnabled && isOrganizationTemplatesLoading)));

    const showGallery = isEnterpriseEdition || showCatalogTemplates;
    const showCategories = categoriesSelectable && (templateCount > 0 || !listsLoading);

    const catalogState = (
        <>
            {showSkeletons && (
                <div aria-busy="true" className="p-4 md:p-6" role="status">
                    <span className="sr-only">Loading project templates</span>

                    <div className="grid max-w-5xl grid-cols-1 gap-4 lg:grid-cols-2">
                        {[0, 1].map((skeletonIndex) => (
                            <div
                                className="flex h-[248px] flex-col gap-3 rounded-lg border border-stroke-neutral-secondary bg-surface-neutral-primary p-5"
                                key={skeletonIndex}
                            >
                                <Skeleton className="h-5 w-1/2" />

                                <Skeleton className="h-4 w-1/3" />

                                <Skeleton className="h-4 w-full" />

                                <Skeleton className="h-4 w-5/6" />

                                <div className="flex gap-2.5">
                                    <Skeleton className="size-[18px]" />

                                    <Skeleton className="size-[18px]" />

                                    <Skeleton className="size-[18px]" />
                                </div>

                                <Skeleton className="mt-auto h-4 w-2/5" />
                            </div>
                        ))}
                    </div>
                </div>
            )}

            {!isLoading && isError && (
                <div className="flex flex-1 items-center justify-center p-6">
                    <EmptyList
                        button={
                            <div className="flex flex-wrap items-center justify-center gap-3">
                                <Button
                                    disabled={isFetching}
                                    icon={isFetching ? <Loader2Icon className="animate-spin" /> : <RefreshCwIcon />}
                                    label={isFetching ? 'Trying again…' : 'Try again'}
                                    onClick={() => void refetch()}
                                    variant="outline"
                                />

                                <Link className="text-sm text-content-brand-primary hover:underline" to={PROJECTS_PATH}>
                                    Back to Projects
                                </Link>
                            </div>
                        }
                        icon={<CircleAlertIcon className="size-10 text-content-destructive-primary" />}
                        message={
                            error instanceof Error && error.message
                                ? `${error.message.replace(/\.$/, '')}. Check your connection and try again.`
                                : 'Check your connection and try again.'
                        }
                        title="Couldn't load project templates"
                    />
                </div>
            )}

            {catalogEnabled && listsLoaded && templateCount === 0 && (
                <div className="flex flex-1 items-center justify-center p-6">
                    <EmptyList
                        button={
                            <Link className="text-sm text-content-brand-primary hover:underline" to={PROJECTS_PATH}>
                                Back to Projects
                            </Link>
                        }
                        icon={<LayoutTemplateIcon className="size-10 text-content-neutral-secondary" />}
                        message="There are no project templates available to import yet."
                        title="No project templates"
                    />
                </div>
            )}
        </>
    );

    // A query that changes without typing (Back, a shared link) is shown in the box.
    useEffect(() => {
        if (query !== lastWrittenQueryRef.current) {
            lastWrittenQueryRef.current = query;

            setSearchText(query);
        }
    }, [query]);

    // "/" jumps to search from anywhere on the page, unless the user is already typing somewhere.
    useEffect(() => {
        const handleKeyDown = (event: KeyboardEvent) => {
            if (event.key !== '/' || event.metaKey || event.ctrlKey || event.altKey || !searchInputRef.current) {
                return;
            }

            const target = event.target as HTMLElement | null;

            if (target && (target.isContentEditable || ['INPUT', 'SELECT', 'TEXTAREA'].includes(target.tagName))) {
                return;
            }

            event.preventDefault();

            searchInputRef.current.focus();
        };

        document.addEventListener('keydown', handleKeyDown);

        return () => document.removeEventListener('keydown', handleKeyDown);
    }, []);

    return (
        <div className="flex size-full flex-col overflow-y-auto bg-surface-main md:overflow-hidden">
            <ProjectTemplatesHeader
                countLabel={countLabel}
                onClearQuery={clearQuery}
                onQueryChange={handleSearchTextChange}
                onSearchArrowDown={focusFirstResult}
                onSearchEnter={openOnlyResult}
                query={searchText}
                searchInputRef={searchInputRef}
                showSearch={showSearch}
            />

            <p aria-live="polite" className="sr-only">
                {liveMessage}
            </p>

            {!showGallery && catalogState}

            {showGallery && (
                <div className="flex flex-col md:min-h-0 md:flex-1 md:flex-row">
                    {showCategories && (
                        <ProjectTemplatesCategories
                            activeCategoryId={activeCategory?.id}
                            categories={categories}
                            totalCount={searchMatchCount}
                        />
                    )}

                    <section
                        aria-label="Project templates"
                        className={twMerge(
                            'min-w-0 flex-1 md:overflow-y-auto',
                            showCatalogTemplates ? 'p-4 md:p-6' : 'flex flex-col'
                        )}
                        ref={resultsRef}
                    >
                        <EEVersion hidden>
                            <div
                                className={twMerge(
                                    '*:max-w-5xl empty:hidden',
                                    showCatalogTemplates ? 'mb-8' : 'p-4 md:p-6'
                                )}
                            >
                                <OrganizationTemplatesSection
                                    hasOrganizationTemplates={allOrganizationTemplates.length > 0}
                                    isError={isOrganizationTemplatesError}
                                    isLoading={isOrganizationTemplatesLoading}
                                    organizationTemplates={organizationTemplates}
                                />
                            </div>
                        </EEVersion>

                        {catalogState}

                        {featuredTemplates.length > 0 && (
                            <section aria-labelledby={featuredHeadingId} className="mb-8 max-w-5xl">
                                <h2
                                    className="mb-3 text-sm font-semibold text-content-neutral-primary"
                                    id={featuredHeadingId}
                                >
                                    Featured
                                </h2>

                                <div className="flex flex-col gap-4">
                                    {featuredTemplates.map((template) => (
                                        <ProjectTemplateFeaturedCard
                                            environmentName={environmentName}
                                            existingProjectCount={projectCountsByName.get(template.name) ?? 0}
                                            key={template.id}
                                            missingConnectionCount={getMissingConnectionCount(template)}
                                            template={template}
                                        />
                                    ))}
                                </div>
                            </section>
                        )}

                        {gridTemplates.length > 0 && (
                            <section aria-labelledby={featuredTemplates.length > 0 ? allTemplatesHeadingId : undefined}>
                                {featuredTemplates.length > 0 && (
                                    <h2
                                        className="mb-3 text-sm font-semibold text-content-neutral-primary"
                                        id={allTemplatesHeadingId}
                                    >
                                        All templates
                                    </h2>
                                )}

                                <ul className="grid max-w-5xl grid-cols-1 gap-4 lg:grid-cols-2">
                                    {gridTemplates.map((template) => (
                                        <li key={template.id}>
                                            <ProjectTemplateCard
                                                environmentName={environmentName}
                                                existingProjectCount={projectCountsByName.get(template.name) ?? 0}
                                                headingLevel={featuredTemplates.length > 0 ? 'h3' : 'h2'}
                                                missingConnectionCount={getMissingConnectionCount(template)}
                                                template={template}
                                            />
                                        </li>
                                    ))}
                                </ul>
                            </section>
                        )}

                        {catalogEnabled && listsLoaded && templateCount > 0 && resultCount === 0 && (
                            <EmptyList
                                button={
                                    <div className="flex flex-wrap items-center justify-center gap-3">
                                        {matchesInOtherCategories > 0 && (
                                            <Button label="Search all categories" onClick={searchAllCategories} />
                                        )}

                                        {searchText && (
                                            <Button label="Clear search" onClick={clearQuery} variant="outline" />
                                        )}
                                    </div>
                                }
                                className="max-w-5xl py-16"
                                icon={<SearchIcon className="size-10 text-content-neutral-secondary" />}
                                message={noResultsCopy.message}
                                title={noResultsCopy.title}
                            />
                        )}
                    </section>
                </div>
            )}
        </div>
    );
};

export default ProjectTemplates;
