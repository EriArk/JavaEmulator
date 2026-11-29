// SPDX-License-Identifier: GPL-3.0-only
export function mkdirFor(fs,path) { fs.mkdirTree(path.slice(0,path.lastIndexOf('/')) || '/'); }
function binary(data) {
    let result='';
    for (let i=0;i<data.length;i+=8192) result+=String.fromCharCode(...data.subarray(i,i+8192));
    return btoa(result);
}
// Keep mutable guest files in the portable game-library save, including games
// which use open() directly beside their scripts instead of engine_save.
export function watch(mp, fs, overlay, gameRoot, sharedSaves = true) {
    let dirty=new Set();
    function changed(path) {
        if (typeof path!=='string') return;
        path=mp._module.PATH_FS.resolve(path);
        if (path.startsWith(gameRoot+'/') || (sharedSaves && (path.startsWith('/Saves/') || path==='/settings.txt'))) dirty.add(path);
    }
    for (const name of ['close','rename','unlink','rmdir','mkdir']) {
        const original=fs[name];
        fs[name]=function(...args) {
            const written=name==='close' && (args[0].flags & 3)!==0 ? args[0].path : null;
            const result=original.apply(fs,args);
            if (name==='close') changed(written);
            else { changed(args[0]); if (name==='rename') changed(args[1]); }
            return result;
        };
    }
    return ()=>{
        if (!dirty.size) return;
        function record(path) {
            // A directory entry represents the entire subtree as of this write.
            for (const saved of Object.keys(overlay)) if (saved.startsWith(path+'/')) delete overlay[saved];
            let state;
            try { state=fs.stat(path); } catch(e) { overlay[path]=null; return; }
            if (fs.isDir(state.mode)) {
                overlay[path]=true;
                for (const child of fs.readdir(path)) if (child!=='.' && child!=='..') record(path+'/'+child);
            } else overlay[path]=binary(fs.readFile(path));
        }
        for (const path of dirty) record(path);
        dirty.clear();
        self.postMessage({save:JSON.stringify(overlay)});
    };
}
