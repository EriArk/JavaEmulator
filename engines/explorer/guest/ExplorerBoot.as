// SPDX-License-Identifier: GPL-3.0-only
class ExplorerBoot {
    static function main() {
        var entry:String = _root.entry;
        var lf:Object = new Object();
        _global.LF = lf;
        lf.CSystemData = {
            IsLFPlatform: function() { return true; },
            GetCurrentTitlePath: function() { return "./"; },
            FindAudio: function(name) { return "/LF/Base/L3B_en/Audio/" + name; },
            GetLocalDataPath: function(player, group) { return "players/" + player + "/" + group + "/"; },
            GetUploadDataPath: function(group) { return "upload/" + group + "/"; }
        };
        lf.CSystem = {GetCurrentPlayerID: function() { return 1; }};
        lf.RTC = {kRTC_SetByDevice:1, GetRTCAccuracy:function() { return 1; },
            GetSeconds:function() { return Math.floor((new Date()).getTime() / 1000); }};
        lf.CMicroDownloads = {get:function() { return []; }};
        lf.CConsumable = {Get:function() { return []; }};
        var store = SharedObject.getLocal("explorer-files","/");
        lf.File = function(path, mode) {
            this.lines = mode == "w" ? [] : store.data[path];
            this.cursor = 0;
            this.readline = function() { return this.cursor < this.lines.length ? this.lines[this.cursor++] : null; };
            this.writeline = function(line) { this.lines.push(line); };
            this.close = function() { if (mode == "w") { store.data[path] = this.lines; store.flush(); } };
        };
        lf.File.exists = function(path) { return store.data[path] != undefined; };
        // Queue long sound loops one batch at a time. Some Flash Lite titles request
        // tens of thousands of repeats, even after the playback cursor reaches EOF.
        var nativeStart:Function = Sound.prototype.start;
        Sound.prototype.start = function(offset, loops) {
            var sound = this;
            if (this.explorerLoopHandler != undefined && this.onSoundComplete == this.explorerLoopHandler)
                this.onSoundComplete = this.explorerCompletion;
            delete this.explorerLoopHandler;
            if (loops > 16) {
                var remaining = loops;
                this.explorerCompletion = this.onSoundComplete;
                this.explorerLoopHandler = function() {
                    if (remaining > 0) {
                        var batch = Math.min(remaining, 16);
                        remaining -= batch;
                        nativeStart.call(sound, 0, batch);
                    } else {
                        sound.onSoundComplete = sound.explorerCompletion;
                        delete sound.explorerLoopHandler;
                        if (sound.onSoundComplete != undefined) sound.onSoundComplete();
                    }
                };
                this.onSoundComplete = this.explorerLoopHandler;
                remaining -= 16;
                loops = 16;
            }
            nativeStart.call(this, offset, loops);
        };
        lf.AppManager = function() {};
        lf.AppManager.PopApp = function() { _global.fscommand("quit"); };
        _root.loadMovie(entry);
    }
}
