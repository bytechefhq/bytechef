import {type AgentsFilterType} from '@/pages/automation/agents/components/AgentsFilterLeftSidebarNav';
import {type DataSyncsFilterType} from '@/pages/automation/data-syncs/components/DataSyncsFilterLeftSidebarNav';

interface ContentFilterTitleProps {
    agentsFilter?: AgentsFilterType;
    allTitle: string;
    dataSyncsFilter?: DataSyncsFilterType;
    entityTitle: string;
    filterTitle?: string;
}

const getContentFilterTitle = ({
    agentsFilter,
    allTitle,
    dataSyncsFilter,
    entityTitle,
    filterTitle,
}: ContentFilterTitleProps) => {
    const contentFilter = agentsFilter ?? dataSyncsFilter;

    if (!contentFilter) {
        return filterTitle ?? allTitle;
    }

    const contentTitle = agentsFilter ? 'agents' : 'data syncs';
    const withTitle = contentFilter === 'scheduled' ? `with scheduled ${contentTitle}` : `with ${contentTitle}`;

    return filterTitle ? `${filterTitle}, ${withTitle}` : `${entityTitle} ${withTitle}`;
};

export default getContentFilterTitle;
