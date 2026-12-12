import BetaBadge from '@/shared/components/BetaBadge';
import Header from '@/shared/layout/Header';

const ApiPlatformLeftSidebarHeader = () => (
    <Header
        title={
            <span className="flex items-center gap-2">
                API Collections
                <BetaBadge />
            </span>
        }
    />
);

export default ApiPlatformLeftSidebarHeader;
