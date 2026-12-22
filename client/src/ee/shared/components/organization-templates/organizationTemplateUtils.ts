import {TemplateSource} from '@/shared/middleware/graphql';
import {QueryClient} from '@tanstack/react-query';

export const formatOrganizationTemplateDate = (timestamp: number) => {
    const date = new Date(timestamp);

    return `${date.toLocaleDateString()} ${date.toLocaleTimeString()}`;
};

export const refreshOrganizationTemplateQueries = (queryClient: QueryClient, uuid?: string) => {
    const queryKeys: unknown[][] = [
        ['organizationTemplateBySource'],
        ['organizationTemplatePublishRefusal'],
        ['organizationTemplates'],
    ];

    if (uuid) {
        queryKeys.push(
            ['organizationTemplate', {uuid}],
            ['projectTemplate', {id: uuid, source: TemplateSource.Organization}],
            ['workflowTemplate', {id: uuid, source: TemplateSource.Organization}]
        );
    }

    return Promise.all(queryKeys.map((queryKey) => queryClient.invalidateQueries({queryKey})));
};
