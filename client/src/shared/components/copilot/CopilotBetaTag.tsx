import BetaBadge from '@/shared/components/BetaBadge';
import {twMerge} from 'tailwind-merge';

interface CopilotBetaTagPropsI {
    className?: string;
}

const CopilotBetaTag = ({className}: CopilotBetaTagPropsI) => (
    <span aria-hidden="true" className={twMerge('pointer-events-none absolute -top-1 -right-1.5 flex', className)}>
        <BetaBadge className="px-[3px] py-0 text-[7px] leading-[9px]" />
    </span>
);

export default CopilotBetaTag;
