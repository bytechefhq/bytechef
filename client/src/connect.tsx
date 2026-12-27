import {guardDomAgainstTranslation} from '@/shared/util/guardDomAgainstTranslation';
import {useConnectDialog} from '@bytechef/embedded';
import {useEffect, useRef, useState} from 'react';
import {createRoot} from 'react-dom/client';

import './connect.css';

const ENVIRONMENTS = ['DEVELOPMENT', 'STAGING', 'PRODUCTION'] as const;

interface JwtPayloadI {
    environmentId: number;
    exp: number;
    integrationId: number;
}

interface TokenDataI {
    environment: string;
    integrationId: number;
    jwtToken: string;
}

type ParseResultType =
    | {status: 'error'; reason: 'corrupted'}
    | {status: 'error'; reason: 'expired'}
    | {status: 'success'; tokenData: TokenDataI};

function decodeJwtPayload(jwtToken: string): JwtPayloadI | null {
    try {
        let payloadBase64 = jwtToken.split('.')[1];

        payloadBase64 = payloadBase64.replace(/-/g, '+').replace(/_/g, '/');

        const paddingNeeded = (4 - (payloadBase64.length % 4)) % 4;

        payloadBase64 += '='.repeat(paddingNeeded);

        const payloadJson = atob(payloadBase64);

        return JSON.parse(payloadJson) as JwtPayloadI;
    } catch (error) {
        console.error('Failed to decode JWT payload:', error);

        return null;
    }
}

function parseTokenData(jwtToken: string): ParseResultType {
    const payload = decodeJwtPayload(jwtToken);

    if (!payload) {
        return {reason: 'corrupted', status: 'error'};
    }

    if (!Number.isFinite(payload.exp) || !Number.isFinite(payload.integrationId)) {
        return {reason: 'corrupted', status: 'error'};
    }

    if (payload.exp * 1000 < Date.now()) {
        return {reason: 'expired', status: 'error'};
    }

    const environment = ENVIRONMENTS[payload.environmentId];

    if (!environment) {
        return {reason: 'corrupted', status: 'error'};
    }

    return {
        status: 'success',
        tokenData: {
            environment,
            integrationId: payload.integrationId,
            jwtToken,
        },
    };
}

interface ConnectAppPropsI {
    integrationInstanceId?: number;
    newConnection: boolean;
    onClose: () => void;
    onConnected: (integrationInstanceId: number) => void;
    tokenData: TokenDataI;
}

function ConnectApp({integrationInstanceId, newConnection, onClose, onConnected, tokenData}: ConnectAppPropsI) {
    const openDialogRef = useRef<(() => void) | null>(null);

    const dialog = useConnectDialog({
        baseUrl: window.location.origin,
        environment: tokenData.environment,
        integrationId: String(tokenData.integrationId),
        integrationInstanceId: integrationInstanceId === undefined ? undefined : String(integrationInstanceId),
        jwtToken: tokenData.jwtToken,
        newConnection,
        onClose,
        onConnected,
    });

    openDialogRef.current = dialog.openDialog;

    useEffect(() => {
        openDialogRef.current?.();
    }, []);

    return null;
}

type ConnectPageStateType = 'closed' | 'error' | 'expired' | 'loading' | 'ready';

export function ConnectPage() {
    const [connectedInstanceId, setConnectedInstanceId] = useState<number | undefined>(undefined);
    const [newConnection, setNewConnection] = useState(false);
    const [pageState, setPageState] = useState<ConnectPageStateType>('loading');
    const [tokenData, setTokenData] = useState<TokenDataI | null>(null);

    useEffect(() => {
        const urlParams = new URLSearchParams(window.location.search);
        const jwtToken = urlParams.get('token');

        if (!jwtToken) {
            setPageState('expired');

            return;
        }

        const parseResult = parseTokenData(jwtToken);

        if (parseResult.status === 'error') {
            setPageState(parseResult.reason === 'expired' ? 'expired' : 'error');

            return;
        }

        setNewConnection(urlParams.get('newConnection') === 'true');
        setTokenData(parseResult.tokenData);
        setPageState('ready');
    }, []);

    return (
        <>
            {(pageState === 'expired' || pageState === 'error') && (
                <div className="connect-container">
                    <div className="connect-card">
                        {pageState === 'expired' && (
                            <div className="connect-expired">
                                <div className="connect-expired-icon">&#9888;</div>

                                <h2>Link Expired</h2>

                                <p>This connection link has expired. Please request a new link from your MCP client.</p>
                            </div>
                        )}

                        {pageState === 'error' && (
                            <div className="connect-expired">
                                <div className="connect-expired-icon">&#9888;</div>

                                <h2>Invalid Link</h2>

                                <p>
                                    This connection link is invalid or corrupted. Please request a new link from your
                                    MCP client.
                                </p>
                            </div>
                        )}
                    </div>
                </div>
            )}

            {pageState === 'closed' && (
                <div className="connect-container">
                    <div className="connect-card">
                        <div className="connect-closed">
                            <div className="connect-closed-icon">&#10003;</div>

                            <h2>You can close this tab</h2>

                            <p>Return to the application that sent you here to continue.</p>

                            <button
                                className="connect-reopen-button"
                                onClick={() => setPageState('ready')}
                                type="button"
                            >
                                Manage connection again
                            </button>
                        </div>
                    </div>
                </div>
            )}

            {pageState === 'ready' && tokenData && (
                <ConnectApp
                    integrationInstanceId={connectedInstanceId}
                    newConnection={newConnection && connectedInstanceId === undefined}
                    onClose={() => setPageState('closed')}
                    onConnected={setConnectedInstanceId}
                    tokenData={tokenData}
                />
            )}
        </>
    );
}

guardDomAgainstTranslation();

const rootElement = document.getElementById('connect-root');

if (rootElement) {
    createRoot(rootElement).render(<ConnectPage />);
}
