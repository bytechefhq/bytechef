import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import {Skeleton} from '@/components/ui/skeleton';
import OrganizationTemplatesSection from '@/ee/pages/automation/templates/components/OrganizationTemplatesSection';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {TemplatesLayoutContainerCategoryFilters} from '@/pages/automation/templates/components/layout-container/TemplatesLayoutContainerCategoryFilters';
import {useTemplatesEnabled} from '@/pages/automation/templates/hooks/useTemplatesEnabled';
import {useTemplatesFilters} from '@/pages/automation/templates/hooks/useTemplatesFilters';
import ProjectTemplateCard from '@/pages/automation/templates/project-templates/components/ProjectTemplateCard';
import ProjectTemplateFeaturedCard from '@/pages/automation/templates/project-templates/components/ProjectTemplateFeaturedCard';
import ProjectTemplatesCategories from '@/pages/automation/templates/project-templates/components/ProjectTemplatesCategories';
import ProjectTemplatesHeader from '@/pages/automation/templates/project-templates/components/ProjectTemplatesHeader';
import {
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
import {useDebouncedCallback} from 'use-debounce';

const PROJECTS_PATH = '/automation/projects';

const templatesLabel = (count: number) => (count === 1 ? '1 template' : `${count} templates`);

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
        () => (preBuiltProjectTemplates ?? []).filter((template) => template.id).map(toGalleryProjectTemplate),
        [preBuiltProjectTemplates]
    );

    const searchMatches = useMemo(
        () => templates.filter((template) => matchesTemplateQuery(template, searchText)),
        [templates, searchText]
    );

    const categories = useMemo(() => getGalleryCategories(templates, searchMatches), [templates, searchMatches]);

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

    const showCategories = categories.length > 1;

    const activeCategory = showCategories
        ? categories.find((galleryCategory) => galleryCategory.id === category)
        : undefined;

    const results = activeCategory
        ? searchMatches.filter((template) => template.categoryIds.includes(activeCategory.id))
        : searchMatches;

    // Matches the selected category hides: say so instead of claiming nothing matches.
    const matchesInOtherCategories = activeCategory && searchText && results.length === 0 ? searchMatches.length : 0;

    const filtered = !!searchText || !!activeCategory;

    // Featured templates lead the page while browsing; once filtering, every match is an ordinary result.
    const featuredTemplates = filtered ? [] : results.filter((template) => template.featured);
    const gridTemplates = filtered ? results : results.filter((template) => !template.featured);

    let countLabel: string | undefined;

    if (catalogEnabled && !isLoading && !isError) {
        countLabel = filtered
            ? `${results.length} of ${templatesLabel(templates.length)}`
            : templatesLabel(templates.length);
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
        if (results.length === 1) {
            void navigate(results[0].id, {state: {templatesSearch: locationSearch}});
        }
    };

    const focusFirstResult = () => resultsRef.current?.querySelector<HTMLAnchorElement>('a[href]')?.focus();

    let liveMessage = '';

    if (!isLoading && !isError && templates.length > 0) {
        liveMessage = results.length > 0 ? `${templatesLabel(results.length)} shown` : 'No project templates match';
    }

    const showCatalogTemplates = !isLoading && !isError && templates.length > 0;

    const organizationTemplatesSection = (
        <OrganizationTemplatesSection category={category ?? ''} query={query} type={OrganizationTemplateType.Project} />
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
                showSearch={!catalogEnabled || (!isError && (isLoading || templates.length > 0))}
            />

            <p aria-live="polite" className="sr-only">
                {liveMessage}
            </p>

            {!showCatalogTemplates && (
                <EEVersion hidden>
                    <div className="flex flex-col gap-6 p-4 *:max-w-5xl empty:hidden md:min-h-0 md:overflow-y-auto md:p-6">
                        {!catalogEnabled && <TemplatesLayoutContainerCategoryFilters />}

                        {organizationTemplatesSection}
                    </div>
                </EEVersion>
            )}

            {isLoading && (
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

            {catalogEnabled && !isLoading && !isError && templates.length === 0 && (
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

            {showCatalogTemplates && (
                <div className="flex flex-col md:min-h-0 md:flex-1 md:flex-row">
                    {showCategories && (
                        <ProjectTemplatesCategories
                            activeCategoryId={activeCategory?.id}
                            categories={categories}
                            totalCount={searchMatches.length}
                        />
                    )}

                    <section
                        aria-label="Project templates"
                        className="min-w-0 flex-1 p-4 md:overflow-y-auto md:p-6"
                        ref={resultsRef}
                    >
                        <EEVersion hidden>
                            <div className="mb-8 max-w-5xl empty:hidden">{organizationTemplatesSection}</div>
                        </EEVersion>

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

                        {results.length === 0 && (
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
