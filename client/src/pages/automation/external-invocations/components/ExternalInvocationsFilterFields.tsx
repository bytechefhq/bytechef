import ComboBox, {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import DatePicker from '@/components/DatePicker/DatePicker';
import {Label} from '@/components/ui/label';
import {useExternalInvocations} from '@/pages/automation/external-invocations/hooks/useExternalInvocations';
import {
    ANY_FILTER_OPTION,
    EXTERNAL_INVOCATION_SOURCE_OPTIONS,
    EXTERNAL_INVOCATION_STATUS_OPTIONS,
} from '@/pages/automation/external-invocations/utils/externalInvocationFilterOptions';
import {sourceHasA2aServer, sourceHasMcpServer} from '@/pages/automation/external-invocations/utils/sourceServers';
import {PlatformType} from '@/shared/middleware/graphql';

interface ExternalInvocationsFilterFieldsProps {
    a2aServerOptions?: Array<ComboBoxItemType>;
    appOptions?: Array<ComboBoxItemType>;
    externalInvocations: ReturnType<typeof useExternalInvocations>;
    mcpServerOptions?: Array<ComboBoxItemType>;
    type: PlatformType;
}

const ExternalInvocationsFilterFields = ({
    a2aServerOptions,
    appOptions,
    externalInvocations,
    mcpServerOptions,
    type,
}: ExternalInvocationsFilterFieldsProps) => {
    const {
        filterA2aServerId,
        filterAppId,
        filterEndDate,
        filterMcpServerId,
        filterSource,
        filterStartDate,
        filterStatus,
        handleA2aServerChange,
        handleAppChange,
        handleEndDateChange,
        handleMcpServerChange,
        handleSourceChange,
        handleStartDateChange,
        handleStatusChange,
    } = externalInvocations;

    const sourceOptions = EXTERNAL_INVOCATION_SOURCE_OPTIONS[type];

    return (
        <>
            {sourceOptions.length > 1 && (
                <div className="flex flex-col space-y-2">
                    <Label>Source</Label>

                    <ComboBox
                        items={[ANY_FILTER_OPTION, ...sourceOptions]}
                        onChange={handleSourceChange}
                        value={filterSource}
                    />
                </div>
            )}

            <div className="flex flex-col space-y-2">
                <Label>Status</Label>

                <ComboBox
                    items={EXTERNAL_INVOCATION_STATUS_OPTIONS}
                    onChange={handleStatusChange}
                    value={filterStatus}
                />
            </div>

            {sourceHasMcpServer(filterSource) && mcpServerOptions && mcpServerOptions.length > 0 && (
                <div className="flex flex-col space-y-2">
                    <Label>MCP Server</Label>

                    <ComboBox
                        aria-label="MCP Server"
                        items={[ANY_FILTER_OPTION, ...mcpServerOptions]}
                        onChange={handleMcpServerChange}
                        value={filterMcpServerId}
                    />
                </div>
            )}

            {sourceHasA2aServer(filterSource) && a2aServerOptions && a2aServerOptions.length > 0 && (
                <div className="flex flex-col space-y-2">
                    <Label>A2A Server</Label>

                    <ComboBox
                        aria-label="A2A Server"
                        items={[ANY_FILTER_OPTION, ...a2aServerOptions]}
                        onChange={handleA2aServerChange}
                        value={filterA2aServerId}
                    />
                </div>
            )}

            {appOptions && appOptions.length > 0 && (
                <div className="flex flex-col space-y-2">
                    <Label>App</Label>

                    <ComboBox
                        aria-label="App"
                        items={[ANY_FILTER_OPTION, ...appOptions]}
                        onChange={handleAppChange}
                        value={filterAppId}
                    />
                </div>
            )}

            <div className="flex flex-col space-y-2">
                <Label>Start date</Label>

                <DatePicker onChange={handleStartDateChange} value={filterStartDate} />
            </div>

            <div className="flex flex-col space-y-2">
                <Label>End date</Label>

                <DatePicker onChange={handleEndDateChange} value={filterEndDate} />
            </div>
        </>
    );
};

export default ExternalInvocationsFilterFields;
