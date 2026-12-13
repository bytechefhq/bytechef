import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {Tag} from '@/shared/middleware/graphql';
import {TagIcon} from 'lucide-react';

export const ASSET_FILES2_PATH = '/automation/asset-files2';

interface AssetFiles2LeftSidebarNavProps {
    loading: boolean;
    tagId: string | null;
    tags: Tag[];
}

const AssetFiles2LeftSidebarNav = ({loading, tagId, tags}: AssetFiles2LeftSidebarNavProps) => (
    <LeftSidebarFilterNav
        emptyMessage="No defined tags."
        icon={<TagIcon className="mr-1 size-4" />}
        items={tags.map((tag) => ({
            current: tag.id === tagId,
            id: tag.id,
            name: tag.name,
            toLink: `${ASSET_FILES2_PATH}?tagId=${tag.id}`,
        }))}
        leadItem={{current: !tagId, name: 'All Files', toLink: ASSET_FILES2_PATH}}
        loading={loading}
        title="Tags"
    />
);

export default AssetFiles2LeftSidebarNav;
