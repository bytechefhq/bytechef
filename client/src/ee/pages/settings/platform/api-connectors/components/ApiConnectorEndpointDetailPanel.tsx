import Badge from '@/components/Badge/Badge';
import {Sheet, SheetCloseButton, SheetContent, SheetHeader, SheetTitle} from '@/components/ui/sheet';
import MonacoEditorLoader from '@/shared/components/MonacoEditorLoader';
import CopilotIconButton from '@/shared/components/copilot/CopilotIconButton';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {Suspense, lazy} from 'react';
import {twMerge} from 'tailwind-merge';

import {getHttpMethodBadgeColor} from '../utils/httpMethod-utils';
import useApiConnectorEndpointDetailPanel from './hooks/useApiConnectorEndpointDetailPanel';

const MonacoEditorWrapper = lazy(() => import('@/shared/components/MonacoEditorWrapper'));

const ApiConnectorEndpointDetailPanel = () => {
    const {
        apiConnectorName,
        calculateEditorHeight,
        copilotEnabled,
        copilotPanelOpen,
        editorOptions,
        endpointRemoved,
        endpointYaml,
        handleCopilotClick,
        handleCopilotClose,
        handleOpenChange,
        isOpen,
        selectedEndpoint,
        specification,
    } = useApiConnectorEndpointDetailPanel();

    if (!selectedEndpoint) {
        return null;
    }

    return (
        <Sheet onOpenChange={handleOpenChange} open={isOpen}>
            <SheetContent className="flex w-fit max-w-full flex-row gap-0 p-0 sm:max-w-full" side="right">
                <div className="flex w-[min(36rem,100vw)] min-w-0 flex-col">
                    <SheetHeader className="flex flex-row items-center justify-between gap-1 space-y-0 border-b p-4">
                        <div className="flex flex-col gap-2">
                            <SheetTitle className="flex items-center gap-3">
                                <Badge
                                    className={twMerge('w-20', getHttpMethodBadgeColor(selectedEndpoint.httpMethod))}
                                    label={selectedEndpoint.httpMethod || 'GET'}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />

                                <span>{selectedEndpoint.name}</span>
                            </SheetTitle>

                            <p className="text-sm text-muted-foreground">{selectedEndpoint.path}</p>
                        </div>

                        <div className="flex items-center gap-1">
                            {copilotEnabled && (
                                <CopilotIconButton ariaLabel="Open Copilot panel" onClick={handleCopilotClick} />
                            )}

                            <SheetCloseButton />
                        </div>
                    </SheetHeader>

                    <div className="flex-1 overflow-y-auto p-4">
                        <div className="flex flex-col gap-4">
                            <div>
                                <h3 className="text-sm font-medium">API Connector</h3>

                                <p className="text-sm text-muted-foreground">{apiConnectorName}</p>
                            </div>

                            {endpointRemoved && (
                                <div className="rounded-md border border-dashed p-4 text-center">
                                    <p className="text-sm text-muted-foreground">
                                        This endpoint was removed from the API connector.
                                    </p>
                                </div>
                            )}

                            {!endpointRemoved && selectedEndpoint.description && (
                                <div>
                                    <h3 className="text-sm font-medium">Description</h3>

                                    <p className="text-sm text-muted-foreground">{selectedEndpoint.description}</p>
                                </div>
                            )}

                            {!endpointRemoved && endpointYaml && (
                                <div>
                                    <h3 className="mb-2 text-sm font-medium">OpenAPI Specification</h3>

                                    <div
                                        className="overflow-hidden rounded-md border"
                                        style={{height: calculateEditorHeight(endpointYaml)}}
                                    >
                                        <Suspense fallback={<MonacoEditorLoader />}>
                                            <MonacoEditorWrapper
                                                defaultLanguage="yaml"
                                                onChange={() => {}}
                                                onMount={() => {}}
                                                options={editorOptions}
                                                value={endpointYaml}
                                            />
                                        </Suspense>
                                    </div>
                                </div>
                            )}

                            {!endpointRemoved && !endpointYaml && specification && (
                                <div>
                                    <h3 className="mb-2 text-sm font-medium">Full Specification</h3>

                                    <div
                                        className="overflow-hidden rounded-md border"
                                        style={{height: calculateEditorHeight(specification)}}
                                    >
                                        <Suspense fallback={<MonacoEditorLoader />}>
                                            <MonacoEditorWrapper
                                                defaultLanguage="yaml"
                                                onChange={() => {}}
                                                onMount={() => {}}
                                                options={editorOptions}
                                                value={specification}
                                            />
                                        </Suspense>
                                    </div>
                                </div>
                            )}

                            {!endpointRemoved && !specification && (
                                <div className="rounded-md border border-dashed p-4 text-center">
                                    <p className="text-sm text-muted-foreground">No specification available.</p>
                                </div>
                            )}
                        </div>
                    </div>
                </div>

                {copilotEnabled && (
                    <CopilotPanel
                        className="h-full shrink-0 border-l border-l-border/50"
                        onClose={handleCopilotClose}
                        open={copilotPanelOpen}
                    />
                )}
            </SheetContent>
        </Sheet>
    );
};

export default ApiConnectorEndpointDetailPanel;
