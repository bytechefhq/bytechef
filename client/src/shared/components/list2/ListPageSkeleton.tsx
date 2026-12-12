import {Skeleton} from '@/components/ui/skeleton';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {LeftSidebarNav} from '@/shared/layout/LeftSidebarNav';
import {twMerge} from 'tailwind-merge';

import ListHeaderSkeleton from './ListHeaderSkeleton';
import {LIST_CONTAINER_CLASS_NAME} from './ListToolbar';

const SKELETON_ROW_COUNT = 8;

interface ListPageSkeletonProps {
    sidebarSections: string[];
    title: string;
}

const ListPageSkeleton = ({sidebarSections, title}: ListPageSkeletonProps) => (
    <LayoutContainer
        header={<ListHeaderSkeleton />}
        leftSidebarBody={sidebarSections.map((sidebarSection) => (
            <LeftSidebarNav body={null} key={sidebarSection} loading title={sidebarSection} />
        ))}
        leftSidebarHeader={<Header position="sidebar" title={title} />}
        leftSidebarWidth="64"
    >
        <div
            aria-busy="true"
            aria-label={`Loading ${title.toLowerCase()}`}
            className={twMerge(
                LIST_CONTAINER_CLASS_NAME,
                'flex w-full flex-col self-start px-4 pt-1 pb-6 3xl:mx-auto 3xl:w-4/5'
            )}
            data-testid="list-page-skeleton"
            role="status"
        >
            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                <div className="h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary" />

                {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                    <div
                        className="flex min-h-12 items-center gap-3 border-b border-stroke-neutral-secondary px-3 last:border-b-0"
                        key={index}
                    >
                        <Skeleton className="size-5" />

                        <Skeleton className="h-4 w-40" />

                        <span className="flex-1" />

                        <Skeleton className="hidden h-4 w-24 sm:block" />

                        <Skeleton className="h-4 w-20" />
                    </div>
                ))}
            </div>
        </div>
    </LayoutContainer>
);

export default ListPageSkeleton;
