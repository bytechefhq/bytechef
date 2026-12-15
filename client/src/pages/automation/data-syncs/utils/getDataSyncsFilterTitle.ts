import {type DataSyncsFilterType} from '@/pages/automation/data-syncs/components/DataSyncsFilterLeftSidebarNav';

const getDataSyncsFilterTitle = (dataSyncsFilter: DataSyncsFilterType, entityTitle: string, filterTitle?: string) => {
    const dataSyncsTitle = dataSyncsFilter === 'scheduled' ? 'with scheduled data syncs' : 'with data syncs';

    return filterTitle ? `${filterTitle}, ${dataSyncsTitle}` : `${entityTitle} ${dataSyncsTitle}`;
};

export default getDataSyncsFilterTitle;
