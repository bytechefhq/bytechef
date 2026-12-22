import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {useSidebar} from '@/components/ui/sidebar';
import useNewLayout from '@/shared/hooks/useNewLayout';
import {SparklesIcon, XIcon} from 'lucide-react';

const AppSidebarNewLayoutCard = () => {
    const {isMobile, state, toggleSidebar} = useSidebar();

    const {disable, dismissCard, dismissSwitchBackCard, enable, showCard, showSwitchBackCard} = useNewLayout();

    const collapsed = state === 'collapsed' && !isMobile;

    if (showSwitchBackCard && !collapsed) {
        return (
            <section
                aria-label="Layout"
                className="flex flex-col items-start gap-2 rounded-lg border border-sidebar-border bg-surface-neutral-primary p-3"
            >
                <div className="flex w-full items-center justify-between">
                    <span className="text-sm font-medium">You&apos;re on the new layout</span>

                    <Button
                        aria-label="Dismiss"
                        className="text-muted-foreground"
                        icon={<XIcon />}
                        onClick={dismissSwitchBackCard}
                        size="iconXs"
                        variant="ghost"
                    />
                </div>

                <Button label="Switch back" onClick={disable} size="sm" variant="outline" />
            </section>
        );
    }

    if (!showCard) {
        return null;
    }

    if (collapsed) {
        return (
            <Tooltip>
                <TooltipTrigger asChild>
                    <Button
                        aria-label="Try the new layout"
                        className="self-center text-content-brand-primary hover:bg-sidebar-accent [&_svg]:size-5"
                        icon={<SparklesIcon />}
                        onClick={toggleSidebar}
                        size="icon"
                        variant="ghost"
                    />
                </TooltipTrigger>

                <TooltipContent side="right">Try the new layout</TooltipContent>
            </Tooltip>
        );
    }

    return (
        <section
            aria-label="New layout"
            className="flex flex-col items-start gap-2 rounded-lg border border-stroke-brand-primary/40 bg-surface-neutral-primary p-3"
        >
            <div className="flex w-full items-center justify-between">
                <Badge icon={<SparklesIcon />} label="New" styleType="primary-outline" weight="semibold" />

                <Button
                    aria-label="Dismiss"
                    className="text-muted-foreground"
                    icon={<XIcon />}
                    onClick={dismissCard}
                    size="iconXs"
                    variant="ghost"
                />
            </div>

            <div className="flex flex-col gap-1">
                <span className="text-sm font-semibold">Try the new layout</span>

                <span className="text-xs text-muted-foreground">
                    Redesigned pages for connections, executions, settings and more.
                </span>
            </div>

            <Button label="Enable" onClick={enable} size="sm" />
        </section>
    );
};

export default AppSidebarNewLayoutCard;
