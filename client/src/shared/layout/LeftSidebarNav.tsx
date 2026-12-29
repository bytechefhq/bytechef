import Badge from '@/components/Badge/Badge';
import {buttonVariants} from '@/components/ui/button';
import {Skeleton} from '@/components/ui/skeleton';
import {cn} from '@/shared/util/cn-utils';
import {ReactNode} from 'react';
import {Link} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import useSkeletonDelayPassed from './useSkeletonDelayPassed';

const SidebarSubtitle = ({title}: {title: string}) => (
    <h4 className="px-2 pr-4 pb-1 text-sm font-medium tracking-tight text-muted-foreground">{title}</h4>
);

const SKELETON_ROW_WIDTHS = ['w-3/4', 'w-1/2', 'w-2/3', 'w-3/5', 'w-4/5'];

// Do not hide this with a `group-has-*` class: a `:has()` rule that reaches into the layout makes the browser restyle
// every list row whenever one row's style changes, which blocks a long list for seconds on its first load.
const LeftSidebarNavSkeleton = ({rows}: {rows: number}) => {
    const skeletonDelayPassed = useSkeletonDelayPassed();

    return (
        <div
            aria-busy="true"
            aria-label="Loading"
            className={skeletonDelayPassed ? undefined : 'invisible'}
            data-testid="left-sidebar-nav-skeleton"
            role="status"
        >
            {Array.from({length: rows}).map((_, rowIndex) => (
                <div className="flex h-9 items-center px-2" key={rowIndex}>
                    <Skeleton className={twMerge('h-4', SKELETON_ROW_WIDTHS[rowIndex % SKELETON_ROW_WIDTHS.length])} />
                </div>
            ))}
        </div>
    );
};

export interface LeftSidebarNavProps {
    body: ReactNode;
    title?: string;
    className?: string;
    loading?: boolean;
    loadingRows?: number;
}

const LeftSidebarNav = ({body, className, loading = false, loadingRows = 4, title}: LeftSidebarNavProps) => (
    <div className={twMerge('mb-4', className)}>
        <div aria-label={title} className="flex flex-col">
            {title && <SidebarSubtitle title={title} />}

            {loading ? <LeftSidebarNavSkeleton rows={loadingRows} /> : body}
        </div>
    </div>
);

const LeftSidebarNavBadge = ({className, label}: {className?: string; label: string}) => (
    <Badge
        className={twMerge('px-1.5 py-0 text-[10px] leading-4', className)}
        label={label}
        styleType="primary-outline"
        weight="semibold"
    />
);

interface LeftSidebarNavItemProps {
    badge?: string;
    className?: string;
    disabled?: boolean;
    item: {
        current: boolean;
        name: string;
        onItemClick?: (id?: number | string) => void;
        id?: number | string;
    };
    toLink?: string;
    icon?: ReactNode;
}

const LeftSidebarNavItem = ({
    badge,
    className,
    disabled = false,
    icon,
    item: {current, id, name, onItemClick},
    toLink = '',
}: LeftSidebarNavItemProps) => (
    <Link
        aria-current={current ? 'page' : undefined}
        aria-disabled={disabled || undefined}
        className={cn(
            buttonVariants({variant: 'ghost'}),
            current
                ? 'bg-accent text-sidebar-accent-foreground hover:bg-accent hover:text-sidebar-accent-foreground'
                : 'text-sidebar-foreground hover:bg-accent hover:text-sidebar-accent-foreground',
            'w-full justify-start px-2 font-normal',
            disabled && 'pointer-events-none opacity-50',
            className
        )}
        onClick={(event) => {
            if (disabled) {
                event.preventDefault();

                return;
            }

            if (onItemClick) {
                onItemClick(id);
            }
        }}
        tabIndex={disabled ? -1 : undefined}
        to={toLink}
    >
        {icon}

        <span className={cn('truncate', current && 'font-semibold')}>{name}</span>

        {badge && <LeftSidebarNavBadge className="ml-auto" label={badge} />}
    </Link>
);

export {LeftSidebarNav, LeftSidebarNavBadge, LeftSidebarNavItem};
