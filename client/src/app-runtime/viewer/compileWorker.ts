import {compileSource} from './compileSource';

self.onmessage = ({data}: MessageEvent<string>) => self.postMessage(compileSource(data));
