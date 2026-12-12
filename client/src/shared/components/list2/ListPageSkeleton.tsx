import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {LeftSidebarNav} from '@/shared/layout/LeftSidebarNav';
import {ReactNode} from 'react';

import ListHeaderSkeleton from './ListHeaderSkeleton';

interface ListPageSkeletonProps {
    list: ReactNode;
    sidebarSections: string[];
    title: string;
}

const ListPageSkeleton = ({list, sidebarSections, title}: ListPageSkeletonProps) => (
    <LayoutContainer
        header={<ListHeaderSkeleton />}
        leftSidebarBody={sidebarSections.map((sidebarSection) => (
            <LeftSidebarNav body={null} key={sidebarSection} loading title={sidebarSection} />
        ))}
        leftSidebarHeader={<Header position="sidebar" title={title} />}
        leftSidebarHidden={sidebarSections.length === 0}
        leftSidebarWidth="64"
    >
        <div className="contents" data-testid="list-page-skeleton">
            {list}
        </div>
    </LayoutContainer>
);

export default ListPageSkeleton;
