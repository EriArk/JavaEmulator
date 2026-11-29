/* SPDX-License-Identifier: GPL-3.0-only */
self.onmessage = async ({data: files}) => {
    try {
        self.pxtTargetBundle = await (await fetch("target.json")).json();
        importScripts("pxtworker.js");
        pxt.setupSimpleCompile();
        pxt.packagesConfigAsync = async () => ({});
        const result = await pxt.simpleCompileAsync(files, {native: false});
        if (!result.success) throw Error(result.errors || "Project compilation failed.");
        postMessage({code: result.outfiles["binary.js"]});
    } catch (error) { postMessage({error: String(error.message || error)}); }
};
