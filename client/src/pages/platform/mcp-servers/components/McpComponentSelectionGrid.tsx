import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import {Card, CardDescription, CardTitle} from '@/components/ui/card';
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

const fallbackIcon = <PackageIcon className="size-8 shrink-0 text-content-neutral-tertiary" />;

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
            <div aria-busy={isLoading} className="grid min-h-96 grid-cols-1 content-start gap-2">
                {isLoading ? (
                    Array.from({length: 6}, (_, index) => (
                        <Card
                            aria-hidden="true"
                            className="flex flex-row items-center gap-3 px-3 py-2"
                            data-testid="mcp-component-card-skeleton"
                            key={index}
                        >
                            <Skeleton className="size-8 shrink-0 rounded-md" />

                            <div className="flex min-w-0 flex-1 flex-col gap-1.5">
                                <Skeleton className="h-4 w-24" />

                                <Skeleton className="h-3 w-3/5" />
                            </div>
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
                                    'flex flex-row items-center gap-3 px-3 py-2 transition-shadow',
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
                                        : component.description || undefined
                                }
                            >
                                {component.icon ? (
                                    <InlineSVG className="size-8 shrink-0" loader={fallbackIcon} src={component.icon}>
                                        {fallbackIcon}
                                    </InlineSVG>
                                ) : (
                                    fallbackIcon
                                )}

                                <div className="flex min-w-0 flex-1 flex-col gap-0.5">
                                    <CardTitle className="truncate text-sm leading-5">
                                        {component.title || component.name}
                                    </CardTitle>

                                    <CardDescription className="truncate text-xs">
                                        {component.description || 'No description available'}
                                    </CardDescription>
                                </div>

                                {added ? (
                                    <Badge label="Already added" styleType="secondary-filled" />
                                ) : (
                                    !!component.clusterElementsCount?.TOOLS && (
                                        <span className="shrink-0 text-xs text-muted-foreground">
                                            {`${component.clusterElementsCount.TOOLS} ${component.clusterElementsCount.TOOLS === 1 ? 'tool' : 'tools'}`}
                                        </span>
                                    )
                                )}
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
