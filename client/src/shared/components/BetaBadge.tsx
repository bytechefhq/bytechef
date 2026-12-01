import Badge from '@/components/Badge/Badge';
import {twMerge} from 'tailwind-merge';

interface BetaBadgePropsI {
    className?: string;
}

const BetaBadge = ({className}: BetaBadgePropsI) => (
    <Badge className={twMerge('shrink-0', className)} label="Beta" styleType="primary-outline" weight="semibold" />
);

export default BetaBadge;
