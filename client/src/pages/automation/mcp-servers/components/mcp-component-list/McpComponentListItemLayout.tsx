import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {McpComponent} from '@/shared/middleware/graphql';
import {ComponentIcon} from 'lucide-react';
import {ReactNode} from 'react';
import InlineSVG from 'react-inlinesvg';

interface McpComponentListItemLayoutPropsI {
    badges?: ReactNode;
    children: ReactNode;
    dialog: ReactNode;
    dropdownMenu: ReactNode;
    iconSrc?: string | null;
    mcpComponent: Pick<McpComponent, 'componentName' | 'componentVersion' | 'lastModifiedDate' | 'title'>;
    subtitle?: string;
    title?: string;
}

const McpComponentListItemLayout = ({
    badges,
    children,
    dialog,
    dropdownMenu,
    iconSrc,
    mcpComponent,
    subtitle,
    title,
}: McpComponentListItemLayoutPropsI) => (
    <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
        <div className="flex items-center gap-2.5 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary px-3 py-1">
            {iconSrc ? (
                <InlineSVG className="size-6 shrink-0" src={iconSrc} />
            ) : (
                <ComponentIcon className="size-6 shrink-0 text-content-neutral-secondary" />
            )}

            <span className="flex min-w-0 flex-1 flex-col">
                <span className="truncate text-sm font-medium">
                    {title || mcpComponent.title || mcpComponent.componentName}
                </span>

                {subtitle && <span className="truncate text-xs text-content-neutral-secondary">{subtitle}</span>}
            </span>

            <div className="mr-4 flex shrink-0 items-center gap-8">
                {badges}

                <Tooltip>
                    <TooltipTrigger asChild>
                        <Badge
                            label={`V${mcpComponent.componentVersion}`}
                            styleType="outline-outline"
                            weight="semibold"
                        />
                    </TooltipTrigger>

                    <TooltipContent>Component Version</TooltipContent>
                </Tooltip>

                {mcpComponent.lastModifiedDate && (
                    <span className="min-w-52 text-right text-xs whitespace-nowrap text-content-neutral-secondary tabular-nums">
                        {`Modified at ${new Date(mcpComponent.lastModifiedDate).toLocaleDateString()} ${new Date(mcpComponent.lastModifiedDate).toLocaleTimeString()}`}
                    </span>
                )}
            </div>

            {dropdownMenu}
        </div>

        <div className="px-3">{children}</div>

        {dialog}
    </div>
);

export default McpComponentListItemLayout;
