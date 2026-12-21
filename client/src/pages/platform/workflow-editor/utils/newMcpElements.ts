const newMcpElementKeys = new Set<string>();

const getKey = (...names: string[]) => names.join('/');

export const markNewMcpElement = (workflowId: string, clusterRootName: string, elementName: string) => {
    newMcpElementKeys.add(getKey(workflowId, clusterRootName, elementName));
};

export const unmarkNewMcpElement = (workflowId: string, clusterRootName: string, elementName: string) => {
    newMcpElementKeys.delete(getKey(workflowId, clusterRootName, elementName));
};

export const isNewMcpElement = (workflowId: string, clusterRootName: string, elementName: string) =>
    newMcpElementKeys.has(getKey(workflowId, clusterRootName, elementName));
