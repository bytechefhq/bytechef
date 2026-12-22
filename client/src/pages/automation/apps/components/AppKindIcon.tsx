import byteChefLogo from '@/assets/logo.svg';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {APP_KIND_LABELS} from '@/pages/automation/apps/constants';
import {AppKind} from '@/shared/middleware/graphql';
import {ServerIcon} from 'lucide-react';

interface AppKindIconProps {
    kind: AppKind;
}

const AppKindIcon = ({kind}: AppKindIconProps) => (
    <Tooltip>
        <TooltipTrigger asChild>
            <span
                aria-label={APP_KIND_LABELS[kind]}
                className="flex shrink-0 items-center justify-center rounded-full border border-stroke-neutral-primary bg-surface-neutral-primary p-1"
                role="img"
            >
                {kind === AppKind.Bytechef ? (
                    <img alt="" className="size-5" src={byteChefLogo} />
                ) : (
                    <ServerIcon className="size-5 p-0.5" />
                )}
            </span>
        </TooltipTrigger>

        <TooltipContent>{APP_KIND_LABELS[kind]}</TooltipContent>
    </Tooltip>
);

export default AppKindIcon;
