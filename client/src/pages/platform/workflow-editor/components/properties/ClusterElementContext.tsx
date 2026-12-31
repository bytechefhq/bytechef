import {createContext, useContext} from 'react';

export interface ClusterElementContextI {
    callerOffered?: boolean;
    clusterElementName: string;
    componentName: string;
    componentVersion: number;
    connectionId?: number;
    connectionRequired?: boolean;
    inputParameters: Record<string, unknown>;
    mcpComponentId?: string;
    mcpServerId?: string;
}

const ClusterElementContext = createContext<ClusterElementContextI | null>(null);

export const ClusterElementProvider = ClusterElementContext.Provider;

export const useClusterElementContext = () => useContext(ClusterElementContext);
