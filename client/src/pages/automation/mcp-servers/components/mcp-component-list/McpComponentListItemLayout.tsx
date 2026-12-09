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
    mcpComponent: McpComponent;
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
    <div>
        <div className="flex items-center gap-2.5 rounded-md py-2.5 pl-3 hover:bg-surface-neutral-primary-hover">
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

            {badges}

            <Tooltip>
                <TooltipTrigger asChild>
                    <Badge
                        className="mr-3"
                        label={`V${mcpComponent.componentVersion}`}
                        styleType="outline-outline"
                        weight="semibold"
                    />
                </TooltipTrigger>

                <TooltipContent>Component Version</TooltipContent>
            </Tooltip>

            <Tooltip>
                <TooltipTrigger className="flex w-20 shrink-0 items-center justify-end text-xs whitespace-nowrap text-content-neutral-secondary tabular-nums">
                    {mcpComponent.lastModifiedDate ? new Date(mcpComponent.lastModifiedDate).toLocaleDateString() : '-'}
                </TooltipTrigger>

                <TooltipContent>
                    {mcpComponent.lastModifiedDate
                        ? `Modified at ${new Date(mcpComponent.lastModifiedDate).toLocaleDateString()} ${new Date(mcpComponent.lastModifiedDate).toLocaleTimeString()}`
                        : 'Modified Date'}
                </TooltipContent>
            </Tooltip>

            {dropdownMenu}
        </div>

        <div className="px-3 py-2">{children}</div>

        {dialog}
    </div>
);

export default McpComponentListItemLayout;
