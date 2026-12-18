import {Skeleton} from '@/components/ui/skeleton';
import Header from '@/shared/layout/Header';
import useSkeletonDelayPassed from '@/shared/layout/useSkeletonDelayPassed';

const ListHeaderSkeleton = () => {
    const skeletonDelayPassed = useSkeletonDelayPassed();

    return (
        <Header
            centerTitle
            position="main"
            right={
                <div className="flex items-center gap-2">
                    <Skeleton className="h-9 w-16 rounded-md" />

                    <Skeleton className="size-9 rounded-md" />

                    <Skeleton className="h-9 w-32 rounded-md" />
                </div>
            }
            title={
                <div
                    aria-busy="true"
                    aria-label="Loading"
                    className="flex items-center gap-2"
                    data-list-loading={skeletonDelayPassed ? undefined : 'page'}
                    data-testid="list-header-skeleton"
                    role="status"
                >
                    <Skeleton className="h-6 w-36" />

                    <Skeleton className="h-5 w-8" />
                </div>
            }
        />
    );
};

export default ListHeaderSkeleton;
