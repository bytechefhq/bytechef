import Switch from '@/components/Switch/Switch';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import {type ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {ChevronRightIcon, PlugIcon} from 'lucide-react';
import {useState} from 'react';
import InlineSVG from 'react-inlinesvg';

interface ToolComponentItemProps {
    component: ComponentDefinitionBasic;
    disabledToolNames: string[];
    enabled: boolean;
    onEnabledChange: (enabled: boolean, toolName?: string) => void;
}

const ToolComponentItem = ({component, disabledToolNames, enabled, onEnabledChange}: ToolComponentItemProps) => {
    const [open, setOpen] = useState(false);

    const {
        data: componentDefinition,
        isError,
        isLoading,
    } = useGetComponentDefinitionQuery({componentName: component.name, componentVersion: component.version}, open);

    const title = component.title || component.name;

    const tools = (componentDefinition?.clusterElements ?? []).filter(
        (clusterElement) => clusterElement.type === 'TOOLS'
    );

    return (
        <li>
            <Collapsible onOpenChange={setOpen} open={open}>
                <div className="flex items-center gap-3 px-4 py-3">
                    <CollapsibleTrigger className="group flex min-w-0 flex-1 items-center gap-3 text-left">
                        <ChevronRightIcon className="size-4 shrink-0 text-content-neutral-secondary transition-transform group-data-[state=open]:rotate-90" />

                        {component.icon ? (
                            <InlineSVG className="size-5 shrink-0" src={component.icon} />
                        ) : (
                            <PlugIcon className="size-5 shrink-0 text-content-neutral-secondary" />
                        )}

                        <span className="truncate text-sm font-medium">{title}</span>

                        {enabled && disabledToolNames.length > 0 && (
                            <span className="shrink-0 text-xs text-content-neutral-secondary">
                                {`${disabledToolNames.length} off`}
                            </span>
                        )}
                    </CollapsibleTrigger>

                    <Switch
                        aria-label={`Use ${title}`}
                        checked={enabled}
                        onCheckedChange={(checked) => onEnabledChange(checked)}
                    />
                </div>

                <CollapsibleContent>
                    <ul aria-label={`${title} tools`} className="flex flex-col gap-3 border-t py-3 pr-4 pl-12">
                        {isLoading && <li className="text-sm text-content-neutral-secondary">Loading tools…</li>}

                        {isError && (
                            <li className="text-sm text-content-destructive-primary">The tools could not be loaded.</li>
                        )}

                        {tools.map((tool) => {
                            const toolTitle = tool.title || tool.name;

                            return (
                                <li className="flex items-center gap-4" key={tool.name}>
                                    <div className="flex min-w-0 flex-1 flex-col">
                                        <span className="text-sm">{toolTitle}</span>

                                        {tool.description && (
                                            <span className="text-xs text-content-neutral-secondary">
                                                {tool.description}
                                            </span>
                                        )}
                                    </div>

                                    <Switch
                                        aria-label={`Use ${title} ${toolTitle}`}
                                        checked={enabled && !disabledToolNames.includes(tool.name)}
                                        disabled={!enabled}
                                        onCheckedChange={(checked) => onEnabledChange(checked, tool.name)}
                                    />
                                </li>
                            );
                        })}
                    </ul>
                </CollapsibleContent>
            </Collapsible>
        </li>
    );
};

export default ToolComponentItem;
