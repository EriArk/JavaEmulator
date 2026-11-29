/* SPDX-License-Identifier: GPL-3.0-only */
(() => {
    const appInfo = Object.freeze(window.abyssTizenInfo);
    delete window.abyssTizenInfo;
    const app = Object.freeze({appInfo, hide() { prompt("abyss-tizen-hide", ""); }, exit() { prompt("abyss-tizen-exit", ""); }});
    window.tizen = {
        application: {
            getCurrentApplication: () => app,
            getAppInfo(id) {
                if (id && id !== appInfo.id) throw new DOMException("Unknown application", "NotFoundError");
                return appInfo;
            }
        },
        preference: {
            exists: key => localStorage.getItem("tizen.preference." + key) !== null,
            setValue: (key, value) => localStorage.setItem("tizen.preference." + key, JSON.stringify(value)),
            getValue(key) {
                const item = localStorage.getItem("tizen.preference." + key);
                if (item === null) throw new DOMException("Unknown preference", "NotFoundError");
                return JSON.parse(item);
            },
            remove: key => localStorage.removeItem("tizen.preference." + key)
        }
    };
    window.abyssTizenKey = key => {
        const event = new Event("tizenhwkey", {bubbles:true, cancelable:true});
        Object.defineProperty(event, "keyName", {value:key});
        document.dispatchEvent(event);
    };
})();
