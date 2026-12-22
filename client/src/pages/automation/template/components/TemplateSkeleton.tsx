import {Skeleton} from '@/components/ui/skeleton';
import TemplateLayoutContainer from '@/pages/automation/template/components/TemplateLayoutContainer';

interface TemplateSkeletonProps {
    fromInternalFlow?: boolean;
}

const TemplateSkeleton = ({fromInternalFlow}: TemplateSkeletonProps) => (
    <TemplateLayoutContainer fromInternalFlow={fromInternalFlow}>
        <div aria-busy="true" className="flex w-7/12 flex-col space-y-5 p-5" role="status">
            <span className="sr-only">Loading template</span>

            <Skeleton className="h-6 w-1/2" />

            <Skeleton className="h-10 w-full" />

            <Skeleton className="h-20 w-full" />

            <Skeleton className="h-20 w-full" />
        </div>

        <div className="flex w-5/12 flex-col items-center gap-6 bg-muted p-10">
            <Skeleton className="h-14 w-48" />

            <Skeleton className="h-14 w-48" />
        </div>
    </TemplateLayoutContainer>
);

export default TemplateSkeleton;
