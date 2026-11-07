import {NodeDataType} from '@/shared/types';
import {Handle, Position} from '@xyflow/react';
import {memo} from 'react';

import useLayoutDirectionStore from '../stores/useLayoutDirectionStore';
import {mapHandlePosition} from '../utils/directionUtils';
import {
    GRAPH_FRAME_HEADER_HEIGHT,
    GRAPH_FRAME_ID_ATTRIBUTE,
    GRAPH_FRAME_MIN_HEIGHT,
    GRAPH_FRAME_MIN_WIDTH,
} from '../utils/graph/graphFrameGeometry';
import styles from './NodeTypes.module.css';

const ReadOnlyGraphFrameNode = ({data, id}: {data: NodeDataType; id: string}) => {
    const layoutDirection = useLayoutDirectionStore((state) => state.layoutDirection);

    const graphId = data.graphFrame?.graphId ?? data.graphId ?? data.taskDispatcherId;
    const height = data.graphFrame?.height ?? GRAPH_FRAME_MIN_HEIGHT;
    const width = data.graphFrame?.width ?? GRAPH_FRAME_MIN_WIDTH;

    return (
        <div
            {...{[GRAPH_FRAME_ID_ATTRIBUTE]: graphId}}
            className="rounded-lg border-2 border-dashed border-stroke-neutral-secondary bg-transparent"
            data-nodetype="graphFrame"
            style={{height, width}}
        >
            <div style={{height: GRAPH_FRAME_HEADER_HEIGHT}} />

            <Handle
                className={styles.handle}
                id={`${id}-top`}
                isConnectable={false}
                position={mapHandlePosition(Position.Top, layoutDirection)}
                type="target"
            />

            <Handle
                className={styles.handle}
                id={`${id}-bottom`}
                isConnectable={false}
                position={mapHandlePosition(Position.Bottom, layoutDirection)}
                type="source"
            />
        </div>
    );
};

export default memo(ReadOnlyGraphFrameNode);
