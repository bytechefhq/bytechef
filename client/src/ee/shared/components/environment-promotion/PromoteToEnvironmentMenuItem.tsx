import Badge from '@/components/Badge/Badge';
import {DropdownMenuItem} from '@/components/DropdownMenu/DropdownMenu';
import BetaBadge from '@/shared/components/BetaBadge';
import {useEnvironmentsQuery} from '@/shared/middleware/graphql';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {RocketIcon} from 'lucide-react';
import {MouseEvent} from 'react';

interface PromoteToEnvironmentMenuItemProps {
    className?: string;
    onClick: (event: MouseEvent<HTMLDivElement>) => void;
}

const PromoteToEnvironmentMenuItem = ({className, onClick}: PromoteToEnvironmentMenuItemProps) => {
    const application = useApplicationInfoStore((state) => state.application);

    const environmentsQuery = useEnvironmentsQuery();

    if (!application) {
        return null;
    }

    if (application.edition !== 'EE') {
        return (
            <DropdownMenuItem
                aria-label="Promote to environment, Enterprise Edition only"
                className={className}
                disabled
            >
                <RocketIcon />

                <span>Promote to environment…</span>

                <BetaBadge className="ml-auto" />

                <Badge className="shrink-0" label="EE" styleType="secondary-outline" weight="semibold" />
            </DropdownMenuItem>
        );
    }

    if ((environmentsQuery.data?.environments?.length ?? 0) < 2) {
        return null;
    }

    return (
        <DropdownMenuItem className={className} onClick={onClick}>
            <RocketIcon />

            <span>Promote to environment…</span>

            <BetaBadge className="ml-auto" />
        </DropdownMenuItem>
    );
};

export default PromoteToEnvironmentMenuItem;
