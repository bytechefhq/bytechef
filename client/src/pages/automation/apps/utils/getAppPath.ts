const getAppPath = (app: {id: string; projectId: string}) => `/automation/projects/${app.projectId}/apps/${app.id}`;

export default getAppPath;
