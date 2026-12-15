import LoadingIcon from '@/components/LoadingIcon';
import {twMerge} from 'tailwind-merge';

interface AiHubViewerLoadingProps {
    className?: string;
    label: string;
}

const AiHubViewerLoading = ({className, label}: AiHubViewerLoadingProps) => (
    <div className={twMerge('flex h-full items-center justify-center text-muted-foreground', className)} role="status">
        <LoadingIcon className="m-0 size-5" />

        <span className="sr-only">{label}</span>
    </div>
);

export default AiHubViewerLoading;
