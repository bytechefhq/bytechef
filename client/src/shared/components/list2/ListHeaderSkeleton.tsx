import {Skeleton} from '@/components/ui/skeleton';
import Header from '@/shared/layout/Header';

const ListHeaderSkeleton = () => (
    <Header
        centerTitle
        position="main"
        right={<Skeleton className="h-9 w-36 rounded-md" />}
        title={
            <div
                aria-busy="true"
                aria-label="Loading"
                className="flex items-center gap-2"
                data-testid="list-header-skeleton"
                role="status"
            >
                <Skeleton className="h-6 w-36" />

                <Skeleton className="h-5 w-8" />
            </div>
        }
    />
);

export default ListHeaderSkeleton;
