import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import {Card, CardContent, CardDescription, CardHeader, CardTitle} from '@/components/ui/card';
import {ScrollArea} from '@/components/ui/scroll-area';
import {Skeleton} from '@/components/ui/skeleton';
import {PackageIcon} from 'lucide-react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

/**
 * The fields a component card renders. Kept structural rather than tied to one definition type: the automation
 * dialog receives REST ComponentDefinitionBasic values and the embedded one GraphQL ComponentDefinition values.
 */
export interface McpSelectableComponentI {
    clusterElementsCount?: {[key: string]: number} | null;
    description?: string | null;
    icon?: string | null;
    id?: string;
    name: string;
    title?: string | null;
    version: number | null;
}

interface McpComponentSelectionGridProps<T extends McpSelectableComponentI> {
    components: T[];
    hiddenComponentCount?: number;
    isComponentAdded?: (component: T) => boolean;
    isLoading: boolean;
    noun?: string;
    onComponentSelect: (component: T) => void;
    onSearchTermChange: (searchTerm: string) => void;
    onShowMore?: () => void;
    searchTerm: string;
}

const McpComponentSelectionGrid = <T extends McpSelectableComponentI>({
    components,
    hiddenComponentCount = 0,
    isComponentAdded,
    isLoading,
    noun = 'components',
    onComponentSelect,
    onSearchTermChange,
    onShowMore,
    searchTerm,
}: McpComponentSelectionGridProps<T>) => (
    <div className="flex h-[60vh] flex-col gap-4 py-4">
        <div className="shrink-0">
            <Input
                aria-label={`Search ${noun}`}
                className="w-full"
                onChange={(event) => onSearchTermChange(event.target.value)}
                placeholder={`Search ${noun} by name...`}
                value={searchTerm}
            />
        </div>

        <ScrollArea className="min-h-0 flex-1">
            <div
                aria-busy={isLoading}
                className="grid min-h-96 grid-cols-1 content-start gap-4 md:grid-cols-2 lg:grid-cols-3"
            >
                {isLoading ? (
                    Array.from({length: 6}, (_, index) => (
                        <Card aria-hidden="true" data-testid="mcp-component-card-skeleton" key={index}>
                            <CardHeader className="justify-items-center pb-2">
                                <Skeleton className="mb-2 size-12 rounded-md" />

                                <Skeleton className="h-4 w-24" />
                            </CardHeader>

                            <CardContent className="flex flex-col items-center gap-1.5 pt-0">
                                <Skeleton className="h-3 w-full" />

                                <Skeleton className="h-3 w-4/5" />

                                <Skeleton className="h-3 w-3/5" />

                                <Skeleton className="mt-2 h-3 w-12" />
                            </CardContent>
                        </Card>
                    ))
                ) : components.length === 0 ? (
                    <div className="col-span-full flex min-h-96 flex-col items-center justify-center gap-2 text-center">
                        <PackageIcon className="size-10 text-muted-foreground" />

                        <p className="text-sm font-medium">{`No ${noun} found`}</p>

                        <p className="text-sm text-muted-foreground">
                            {searchTerm
                                ? `No ${noun} match "${searchTerm}". Try a different search term.`
                                : `There are no ${noun} with tools available.`}
                        </p>
                    </div>
                ) : (
                    components.map((component) => {
                        const added = isComponentAdded?.(component) ?? false;

                        return (
                            <Card
                                aria-disabled={added || undefined}
                                aria-label={component.title || component.name}
                                className={twMerge(
                                    'transition-shadow',
                                    added ? 'cursor-not-allowed opacity-60' : 'cursor-pointer hover:shadow-md'
                                )}
                                key={component.id ?? `${component.name}-${component.version}`}
                                onClick={added ? undefined : () => onComponentSelect(component)}
                                onKeyDown={(event) => {
                                    if (!added && (event.key === 'Enter' || event.key === ' ')) {
                                        event.preventDefault();

                                        onComponentSelect(component);
                                    }
                                }}
                                role="button"
                                tabIndex={added ? undefined : 0}
                                title={
                                    added
                                        ? 'Already added to this server. Edit its tools from the component menu.'
                                        : undefined
                                }
                            >
                                <CardHeader className="pb-2 text-center">
                                    <div className="mx-auto mb-2">
                                        {component.icon ? (
                                            <InlineSVG className="size-12" src={component.icon} />
                                        ) : (
                                            <PackageIcon className="size-12 text-content-neutral-tertiary" />
                                        )}
                                    </div>

                                    <CardTitle className="text-sm">{component.title || component.name}</CardTitle>
                                </CardHeader>

                                <CardContent className="pt-0">
                                    <CardDescription className="line-clamp-3 text-center text-xs">
                                        {component.description || 'No description available'}
                                    </CardDescription>

                                    <div className="mt-2 text-center text-xs text-muted-foreground">
                                        {added ? (
                                            <Badge label="Already added" styleType="secondary-filled" />
                                        ) : (
                                            component.clusterElementsCount?.TOOLS && (
                                                <span>{component.clusterElementsCount.TOOLS} tools</span>
                                            )
                                        )}
                                    </div>
                                </CardContent>
                            </Card>
                        );
                    })
                )}

                {!isLoading && hiddenComponentCount > 0 && onShowMore && (
                    <div className="col-span-full flex justify-center">
                        <Button
                            label={`Show more (${hiddenComponentCount} more)`}
                            onClick={onShowMore}
                            type="button"
                            variant="outline"
                        />
                    </div>
                )}
            </div>
        </ScrollArea>
    </div>
);

export default McpComponentSelectionGrid;
