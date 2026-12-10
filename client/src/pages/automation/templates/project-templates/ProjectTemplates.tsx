import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import {Skeleton} from '@/components/ui/skeleton';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useTemplatesFilters} from '@/pages/automation/templates/hooks/useTemplatesFilters';
import ProjectTemplateCard from '@/pages/automation/templates/project-templates/components/ProjectTemplateCard';
import ProjectTemplatesCategories from '@/pages/automation/templates/project-templates/components/ProjectTemplatesCategories';
import ProjectTemplatesHeader from '@/pages/automation/templates/project-templates/components/ProjectTemplatesHeader';
import {
    getGalleryCategories,
    matchesTemplateQuery,
    toGalleryProjectTemplate,
} from '@/pages/automation/templates/project-templates/utils/projectTemplateGallery';
import {usePreBuiltProjectTemplatesQuery} from '@/shared/middleware/graphql';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {CircleAlertIcon, LayoutTemplateIcon, Loader2Icon, RefreshCwIcon, SearchIcon} from 'lucide-react';
import {useMemo, useRef} from 'react';
import {Link} from 'react-router-dom';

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
    const searchInputRef = useRef<HTMLInputElement>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {category, query = '', setCategory, setQuery} = useTemplatesFilters();

    // The catalog is small, so it loads once and is searched and filtered here: that lets categories come from the
    // templates themselves and lets search match the apps a template uses.
    const {
        data: {preBuiltProjectTemplates} = {},
        error,
        isError,
        isFetching,
        isLoading,
        refetch,
    } = usePreBuiltProjectTemplatesQuery(undefined, {retry: 1});

    const {data: workspaceProjects} = useGetWorkspaceProjectsQuery({id: currentWorkspaceId!}, !!currentWorkspaceId);

    const templates = useMemo(
        () => (preBuiltProjectTemplates ?? []).filter((template) => template.id).map(toGalleryProjectTemplate),
        [preBuiltProjectTemplates]
    );

    const searchMatches = useMemo(
        () => templates.filter((template) => matchesTemplateQuery(template, query)),
        [templates, query]
    );

    const categories = useMemo(() => getGalleryCategories(templates, searchMatches), [templates, searchMatches]);

    const projectCountsByName = useMemo(() => {
        const counts = new Map<string, number>();

        workspaceProjects?.forEach((project) => counts.set(project.name, (counts.get(project.name) ?? 0) + 1));

        return counts;
    }, [workspaceProjects]);

    const showCategories = categories.length > 1;

    const activeCategory = showCategories
        ? categories.find((galleryCategory) => galleryCategory.id === category)
        : undefined;

    const results = activeCategory
        ? searchMatches.filter((template) => template.categoryIds.includes(activeCategory.id))
        : searchMatches;

    // Matches the selected category hides: say so instead of claiming nothing matches.
    const matchesInOtherCategories = activeCategory && query && results.length === 0 ? searchMatches.length : 0;

    const filtered = !!query || !!activeCategory;

    let countLabel: string | undefined;

    if (!isLoading && !isError) {
        countLabel = filtered
            ? `${results.length} of ${templatesLabel(templates.length)}`
            : templatesLabel(templates.length);
    }

    const noResultsCopy = getNoResultsCopy(query, activeCategory?.label, matchesInOtherCategories);

    const clearQuery = () => {
        setQuery(undefined);

        searchInputRef.current?.focus();
    };

    const searchAllCategories = () => {
        setCategory(undefined);

        searchInputRef.current?.focus();
    };

    let liveMessage = '';

    if (!isLoading && !isError && templates.length > 0) {
        liveMessage = results.length > 0 ? `${templatesLabel(results.length)} shown` : 'No project templates match';
    }

    return (
        <div className="flex size-full flex-col overflow-y-auto bg-surface-main md:overflow-hidden">
            <ProjectTemplatesHeader
                countLabel={countLabel}
                onClearQuery={clearQuery}
                onQueryChange={(value) => setQuery(value || undefined)}
                query={query}
                searchInputRef={searchInputRef}
                showSearch={!isError && (isLoading || templates.length > 0)}
            />

            <p aria-live="polite" className="sr-only">
                {liveMessage}
            </p>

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

            {!isLoading && !isError && templates.length === 0 && (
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

            {!isLoading && !isError && templates.length > 0 && (
                <div className="flex flex-col md:min-h-0 md:flex-1 md:flex-row">
                    {showCategories && (
                        <ProjectTemplatesCategories
                            activeCategoryId={activeCategory?.id}
                            categories={categories}
                            totalCount={searchMatches.length}
                        />
                    )}

                    <section aria-label="Project templates" className="min-w-0 flex-1 p-4 md:overflow-y-auto md:p-6">
                        {results.length > 0 && (
                            <ul className="grid max-w-5xl grid-cols-1 gap-4 lg:grid-cols-2">
                                {results.map((template) => (
                                    <li key={template.id}>
                                        <ProjectTemplateCard
                                            existingProjectCount={projectCountsByName.get(template.name) ?? 0}
                                            template={template}
                                        />
                                    </li>
                                ))}
                            </ul>
                        )}

                        {results.length === 0 && (
                            <EmptyList
                                button={
                                    <div className="flex flex-wrap items-center justify-center gap-3">
                                        {matchesInOtherCategories > 0 && (
                                            <Button label="Search all categories" onClick={searchAllCategories} />
                                        )}

                                        {query && (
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
