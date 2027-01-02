import {type CompileRequestI, compileSource} from './compileSource';

self.onmessage = ({data}: MessageEvent<CompileRequestI>) => self.postMessage(compileSource(data));
