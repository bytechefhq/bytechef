import {Skeleton} from '@/components/ui/skeleton';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {LeftSidebarNav} from '@/shared/layout/LeftSidebarNav';
import {ReactNode} from 'react';

import ListHeaderSkeleton from './ListHeaderSkeleton';

interface ListPageSkeletonProps {
    list: ReactNode;
    sidebarFieldCount?: number;
    sidebarSections: string[];
    title: string;
}

const ListPageSkeleton = ({list, sidebarFieldCount = 0, sidebarSections, title}: ListPageSkeletonProps) => (
    <LayoutContainer
        header={<ListHeaderSkeleton />}
        leftSidebarBody={
            sidebarFieldCount > 0 ? (
                <div className="space-y-4 px-2" data-testid="list-page-skeleton-fields">
                    {Array.from({length: sidebarFieldCount}, (_, index) => (
                        <div className="space-y-2" key={index}>
                            <Skeleton className="h-3 w-20" />

                            <Skeleton className="h-9 w-full" />
                        </div>
                    ))}
                </div>
            ) : (
                sidebarSections.map((sidebarSection) => (
                    <LeftSidebarNav body={null} key={sidebarSection} loading title={sidebarSection} />
                ))
            )
        }
        leftSidebarHeader={<Header position="sidebar" title={title} />}
        leftSidebarHidden={sidebarSections.length === 0 && sidebarFieldCount === 0}
        leftSidebarWidth="64"
    >
        <div className="contents" data-testid="list-page-skeleton">
            {list}
        </div>
    </LayoutContainer>
);

export default ListPageSkeleton;
