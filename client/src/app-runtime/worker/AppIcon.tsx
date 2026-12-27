import {createElement} from 'react';

import type {PictureSizeType} from './protocol';

export interface AppIconProps {
    size?: PictureSizeType;
}

let hasAppIcon = false;

export function setHasAppIcon(hasIcon: boolean) {
    hasAppIcon = hasIcon;
}

export const AppIcon = ({size}: AppIconProps) => {
    if (!hasAppIcon) {
        return null;
    }

    return createElement('appicon', {icon: size === 'large' || size === 'medium' ? size : 'small'});
};
