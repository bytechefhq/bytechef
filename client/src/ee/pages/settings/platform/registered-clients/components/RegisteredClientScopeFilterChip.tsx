import Button from '@/components/Button/Button';
import {XIcon} from 'lucide-react';

export const MANAGEMENT_MCP_SCOPE = 'mcp:management';

interface RegisteredClientScopeFilterChipProps {
    onClear: () => void;
    scope: string;
}

const RegisteredClientScopeFilterChip = ({onClear, scope}: RegisteredClientScopeFilterChipProps) => (
    <div className="inline-flex items-center gap-1 rounded-full border border-stroke-neutral-secondary py-0.5 pr-1 pl-3 text-sm text-content-neutral-primary">
        <span>
            {scope === MANAGEMENT_MCP_SCOPE
                ? 'Signed in to the management MCP server'
                : `Signed in with scope ${scope}`}
        </span>

        <Button aria-label="Clear filter" icon={<XIcon />} onClick={onClear} size="iconXxs" variant="ghost" />
    </div>
);

export default RegisteredClientScopeFilterChip;
