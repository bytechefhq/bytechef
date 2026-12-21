import {Skeleton} from '@/components/ui/skeleton';
import AgentSection from '@/pages/automation/agents/components/detail/AgentSection';
import {twMerge} from 'tailwind-merge';

const LIST_SECTION_TITLES = ['Tools', 'Skills', 'Knowledge base', 'Sub-agents', 'Schedules'];

const AgentDetailContentSkeleton = ({className}: {className?: string}) => (
    <div
        aria-busy="true"
        className={twMerge('mx-auto flex w-full max-w-(--breakpoint-md) flex-col gap-2 self-start p-4', className)}
        data-testid="agent-detail-content-skeleton"
    >
        <Skeleton className="h-9 w-36 rounded-lg" />

        <div className="flex flex-col gap-6">
            <AgentSection title="Instructions">
                <Skeleton className="h-[187px] w-full" />
            </AgentSection>

            <AgentSection title="Model">
                <div className="flex flex-col gap-2">
                    <Skeleton className="h-3.5 w-40" />

                    <Skeleton className="h-[38px] w-full" />
                </div>
            </AgentSection>

            <AgentSection action={<Skeleton className="h-8 w-28" />} title="Channels">
                <Skeleton className="h-[50px] w-full" />
            </AgentSection>

            {LIST_SECTION_TITLES.map((title) => (
                <AgentSection action={<Skeleton className="h-8 w-28" />} key={title} title={title}>
                    <Skeleton className="h-5 w-48" />
                </AgentSection>
            ))}
        </div>
    </div>
);

export default AgentDetailContentSkeleton;
