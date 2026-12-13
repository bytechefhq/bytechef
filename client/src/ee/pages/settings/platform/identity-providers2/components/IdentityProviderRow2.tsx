import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import ListDateCell from '@/shared/components/api-keys2/components/ListDateCell';
import {toOptionalDate} from '@/shared/components/api-keys2/utils/keyList';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {IdentityProviderType} from '@/shared/middleware/graphql';
import {EllipsisVerticalIcon, PencilIcon, Trash2Icon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {
    IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES,
    IDENTITY_PROVIDER_ROW_GRID_CLASS_NAME,
    getIdentityProviderUri,
} from '../utils/identityProviderList';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]'];

interface IdentityProviderRow2Props {
    identityProvider: IdentityProviderType;
    onDeleteClick: (identityProviderId: string) => void;
    onEditClick: (identityProvider: IdentityProviderType) => void;
}

const IdentityProviderRow2 = ({identityProvider, onDeleteClick, onEditClick}: IdentityProviderRow2Props) => {
    const uri = getIdentityProviderUri(identityProvider);

    return (
        <li className={LIST_ROW_CLASS_NAME} {...listRowAttributes(`identity-provider-${identityProvider.id}`)}>
            <div
                className={twMerge(
                    IDENTITY_PROVIDER_ROW_GRID_CLASS_NAME,
                    LIST_ROW_CONTENT_CLASS_NAME,
                    LIST_ROW_HOVER_CLASS_NAME
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        onEditClick(identityProvider);
                    }
                }}
                role="presentation"
            >
                <div className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.name}>
                    <button
                        className={LIST_ROW_NAME_BUTTON_CLASS_NAME}
                        onClick={() => onEditClick(identityProvider)}
                        type="button"
                    >
                        {identityProvider.name}
                    </button>
                </div>

                <div className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.type}>
                    <Badge label={identityProvider.type} styleType="outline-outline" weight="semibold" />
                </div>

                <div
                    className={twMerge(
                        IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.uri,
                        'truncate font-mono text-xs text-content-neutral-secondary'
                    )}
                    title={uri}
                >
                    {uri || '-'}
                </div>

                <div className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.domains}>
                    {identityProvider.domains.map((domain) => (
                        <Badge key={domain} label={domain} styleType="secondary-filled" />
                    ))}
                </div>

                <div className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.status}>
                    <Badge
                        label={identityProvider.enabled ? 'Enabled' : 'Disabled'}
                        styleType={identityProvider.enabled ? 'success-outline' : 'secondary-filled'}
                        weight="semibold"
                    />

                    {identityProvider.enforced && (
                        <Badge label="Enforced" styleType="warning-outline" weight="semibold" />
                    )}
                </div>

                <ListDateCell
                    className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.modified}
                    date={toOptionalDate(identityProvider.lastModifiedDate)}
                    label="Modified"
                />

                <div className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                aria-label={`More actions for ${identityProvider.name}`}
                                icon={<EllipsisVerticalIcon />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end">
                            <DropdownMenuItem
                                icon={<PencilIcon />}
                                label="Edit"
                                onClick={() => onEditClick(identityProvider)}
                            />

                            <DropdownMenuSeparator />

                            <DropdownMenuItem
                                icon={<Trash2Icon />}
                                label="Delete"
                                onClick={() => onDeleteClick(identityProvider.id)}
                                variant="destructive"
                            />
                        </DropdownMenuContent>
                    </DropdownMenu>
                </div>
            </div>
        </li>
    );
};

export default IdentityProviderRow2;
