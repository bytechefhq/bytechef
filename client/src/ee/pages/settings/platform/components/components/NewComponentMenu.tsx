import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import useApiConnectorCreateMenu from '@/ee/pages/settings/platform/api-connectors/components/hooks/useApiConnectorCreateMenu';
import CreateCustomComponentDialog from '@/ee/pages/settings/platform/custom-components/components/CreateCustomComponentDialog';
import UploadCustomComponentDialog from '@/ee/pages/settings/platform/custom-components/components/UploadCustomComponentDialog';
import BetaBadge from '@/shared/components/BetaBadge';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {API_CONNECTORS_SETTINGS_PATH, CUSTOM_COMPONENT_COMPOSER_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {ChevronDownIcon, FileUpIcon, PlusIcon, SparklesIcon, UploadIcon} from 'lucide-react';
import {useNavigate} from 'react-router-dom';

const API_CONNECTOR_NEW_BASE_PATH = `${API_CONNECTORS_SETTINGS_PATH}/new`;

const NewComponentMenu = () => {
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const isTenantAdmin = useIsTenantAdmin();

    const {handleMenuItemClick} = useApiConnectorCreateMenu();

    const navigate = useNavigate();

    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button>
                    New Component
                    <ChevronDownIcon className="ml-2 size-4" />
                </Button>
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                <CreateCustomComponentDialog
                    trigger={
                        <DropdownMenuItem onSelect={(event) => event.preventDefault()}>
                            <PlusIcon className="mr-2 size-4" />
                            Custom Component
                            <BetaBadge className="ml-auto" />
                        </DropdownMenuItem>
                    }
                />

                <UploadCustomComponentDialog
                    trigger={
                        <DropdownMenuItem onSelect={(event) => event.preventDefault()}>
                            <UploadIcon className="mr-2 size-4" />
                            Import Custom Component
                            <BetaBadge className="ml-auto" />
                        </DropdownMenuItem>
                    }
                />

                {isTenantAdmin && copilotEnabled && (
                    <DropdownMenuItem onClick={() => void navigate(CUSTOM_COMPONENT_COMPOSER_SETTINGS_PATH)}>
                        <SparklesIcon className="mr-2 size-4" />
                        Custom Component With AI
                        <BetaBadge className="ml-auto" />
                    </DropdownMenuItem>
                )}

                {isTenantAdmin && <DropdownMenuSeparator />}

                {isTenantAdmin && (
                    <>
                        <DropdownMenuItem onClick={() => handleMenuItemClick(`${API_CONNECTOR_NEW_BASE_PATH}/manual`)}>
                            <PlusIcon className="mr-2 size-4" />
                            API Connector
                            <BetaBadge className="ml-auto" />
                        </DropdownMenuItem>

                        <DropdownMenuItem onClick={() => handleMenuItemClick(`${API_CONNECTOR_NEW_BASE_PATH}/import`)}>
                            <FileUpIcon className="mr-2 size-4" />
                            Import Open API File
                            <BetaBadge className="ml-auto" />
                        </DropdownMenuItem>

                        <DropdownMenuItem onClick={() => handleMenuItemClick(`${API_CONNECTOR_NEW_BASE_PATH}/ai`)}>
                            <SparklesIcon className="mr-2 size-4" />
                            API Connector from Docs URL
                            <BetaBadge className="ml-auto" />
                        </DropdownMenuItem>
                    </>
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

export default NewComponentMenu;
