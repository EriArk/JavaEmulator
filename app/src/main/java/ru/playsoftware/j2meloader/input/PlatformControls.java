/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.input;

import ru.playsoftware.j2meloader.config.ProfileModel;
import static javax.microedition.lcdui.Canvas.*;

/** The same guest keys drive the touch surface and physical mapping editor. */
public final class PlatformControls {
    public static final int APP1 = 0x1201, APP2 = 0x1202, APP3 = 0x1203, APP4 = 0x1204;
    public static final int DELETE = 0x1210, INSERT = 0x1211, F1 = 0x1212, F2 = 0x1213;

    public static final class Button {
        public final int code;
        public final String face, name;
        private Button(int code, String face, String name) {
            this.code = code;
            this.face = face;
            this.name = name;
        }
    }
    private static Button b(int code, String name) { return new Button(code, name, name); }
    private static Button b(int code, String face, String name) { return new Button(code, face, name); }
    static final Button[] DIRECTIONS = {b(KEY_UP,"↑","Up"), b(KEY_DOWN,"↓","Down"),
            b(KEY_LEFT,"←","Left"), b(KEY_RIGHT,"→","Right")};
    private static final Button A = b(KEY_FIRE,"A"), B = b(KEY_SOFT_RIGHT,"B");
    private static final Button START = b('9',"Start"), SELECT = b('7',"Select");
    private static final Button L = b('*',"L"), R = b('#',"R");

    // Each row occupies the right-hand action block. Empty cells preserve the face-button geometry.
    final Button[][] rows;
    private final boolean retro;
    final String prefix;
    private PlatformControls(String id, boolean retro, Button[]... rows) {
        this.prefix = "platform:" + id + ":";
        this.retro = retro;
        this.rows = rows;
    }
    public String slotPrefix() { return prefix; }

    /** Only roles explicitly shared by the two control sets may inherit geometry. */
    public String equivalentSlot(String slot, PlatformControls target) {
        if (!slot.startsWith(prefix)) return null;
        try {
            int code = equivalentCode(Integer.parseInt(slot.substring(prefix.length())),target);
            return code == ControllerInput.UNBOUND ? null : target.prefix + code;
        } catch (NumberFormatException invalidSlot) { return null; }
    }

    public int equivalentCode(int code, PlatformControls target) {
        Button original = find(code);
        if (original != null) for (Button b : target.buttons()) if (original == b) return b.code;
        return ControllerInput.UNBOUND;
    }

    int touchTarget(ProfileModel profile, int code) {
        Integer value = profile.platformTouchMappings == null ? null : profile.platformTouchMappings.get(prefix + code);
        return value != null && find(value) != null ? value : code;
    }
    private static Button[] row(Button... buttons) { return buttons; }

    private static final PlatformControls EXPLORER = new PlatformControls("explorer", true,
            row(b(KEY_FIRE,"A"), b(KEY_SOFT_RIGHT,"B"), b('*',"L"), b('#',"R")),
            row(b('7',"Home"), b('9',"Pause"), b(KEY_SOFT_LEFT,"Hint")));
    private static final PlatformControls DIDJ = new PlatformControls("didj", true,
            row(b(KEY_FIRE,"A"), b(KEY_SOFT_RIGHT,"B"), b('*',"L"), b('#',"R")),
            row(b('7',"Home"), b('9',"Pause"), b(KEY_SOFT_LEFT,"Hint"), b('5',"Brightness")));
    private static final PlatformControls ZAURUS = new PlatformControls("zaurus", true,
            row(b(KEY_FIRE,"OK"), b(KEY_SOFT_RIGHT,"Cancel")), row(b(KEY_SOFT_LEFT,"Menu"), b('5',"Space")));
    private static final PlatformControls ZUNE = new PlatformControls("zune", false, row(b(KEY_CLEAR,"Back"), b(KEY_FIRE,"Select")));
    private static final PlatformControls NSPIRE = new PlatformControls("nspire", true,
            row(b(KEY_FIRE,"Enter"), b(APP1,"Esc"), b(APP2,"Tab")),
            row(b(APP3,"Home"), b(APP4,"Menu"), b(F1,"Doc")),
            row(b(F2,"Ctrl"), b(DELETE,"Del"), b(32,"Space")),
            row(b('7',"7"), b('8',"8"), b('9',"9")), row(b('4',"4"), b('5',"5"), b('6',"6")),
            row(b('1',"1"), b('2',"2"), b('3',"3")), row(b('0',"0")));
    private static final PlatformControls WQX = new PlatformControls("wqx", true,
            row(b(KEY_FIRE,"Enter"), b(KEY_SOFT_RIGHT,"Esc")), row(b('9',"Games"), b('7',"Apps")),
            row(b(KEY_SOFT_LEFT,"F1"), b('5',"F4")), row(b('*',"PgUp"), b('#',"PgDn")));
    private static final PlatformControls BBK = new PlatformControls("bbk", true,
            row(b(KEY_FIRE,"Enter"), b(KEY_SOFT_RIGHT,"Exit")),
            row(b('*',"PgUp"), b('#',"PgDn")), row(b(KEY_SOFT_LEFT,"R")));
    private static final PlatformControls LAVA = new PlatformControls("lavax", false,
            row(b(KEY_FIRE,"Enter"), b(KEY_SOFT_RIGHT,"Esc")), row(b(KEY_SOFT_LEFT,"B"), b(32,"Space")),
            row(b(280,"PgUp"), b(281,"PgDn")), row(b('a',"A"), b('n',"N"), b('m',"M")));
    private static final PlatformControls SPMP = new PlatformControls("spmp8000", true,
            row(b(KEY_SOFT_RIGHT,"×"),b(KEY_FIRE,"○")), row(SELECT, START));
    private static final PlatformControls TWO_BUTTON = new PlatformControls("two_button", true,
            row(B,A), row(SELECT,START));
    private static final PlatformControls GP2X = new PlatformControls("gp2x", true,
            row(L,R), row(null,b('5',"Y"),null), row(A,null,B), row(null,b(KEY_SOFT_LEFT,"X"),null),
            row(SELECT,START), row(b(INSERT,"Vol−"),b(F1,"Stick"),b(DELETE,"Vol+")));
    private static final PlatformControls WIZ = new PlatformControls("wiz", true,
            row(L,R), row(null,b('5',"Y"),null), row(A,null,B), row(null,b(KEY_SOFT_LEFT,"X"),null),
            row(b('7',"Select"),b('9',"Menu")), row(b(INSERT,"Vol−"),b(DELETE,"Vol+")));
    private static final PlatformControls CAANOO = new PlatformControls("caanoo", true,
            row(L,R), row(null,b('5',"Y"),null), row(A,null,B), row(null,b(KEY_SOFT_LEFT,"X"),null),
            row(b('9',"I"),b(DELETE,"Home"),b('7',"II")), row(b(F1,"Stick")));
    private static final PlatformControls ZEEBO = new PlatformControls("zeebo", true,
            row(b('*',"L1"), b('#',"R1"), b(DELETE,"L2"), b(INSERT,"R2")),
            row(b(KEY_SOFT_LEFT,"3"), b('5',"4")), row(b(KEY_SOFT_RIGHT,"2"), b(KEY_FIRE,"1")),
            row(b('7',"Home"), START), row(b(F1,"L3"), b(F2,"R3")));
    private static final PlatformControls GP32 = new PlatformControls("gp32", true,
            row(L,R), row(B,A), row(SELECT,START));
    private static final PlatformControls DINGOO = new PlatformControls("dingoo", true,
            row(L,R), row(null,b(KEY_SOFT_LEFT,"X"),null), row(b('5',"Y"),null,A),
            row(null,B,null), row(SELECT,START));
    private static final PlatformControls GIZMONDO = new PlatformControls("gizmondo", false,
            row(b('#',"L"),b(KEY_CLEAR,"R")), row(null,b(KEY_SOFT_LEFT,"■","Stop"),null),
            row(b('*',"◀◀","Rewind"),null,b(KEY_SOFT_RIGHT,"▶▶","Forward")),
            row(null,b(KEY_FIRE,"▶","Play"),null),
            row(b('2',"Home"),b('4',"Vol","Volume"),b('6',"Light","Brightness")),
            row(b('8',"Zone","Geofence"),b('0',"Power")));
    private static final PlatformControls ESPBOY = new PlatformControls("espboy", true,
            row(null,b(KEY_SOFT_RIGHT,"ESC","ESC (B)")), row(null,b(KEY_FIRE,"ACT","ACT (A)")),
            row(b('7',"LFT","LFT (Select)"),b('9',"RGT","RGT (Start)")));
    private static final PlatformControls THUMBY_COLOR = new PlatformControls("thumby_color", true,
            row(b('*', "LB"), b('#', "RB")), row(B, A), row(b('9', "Menu")));
    private static final PlatformControls THUMBY = new PlatformControls("thumby", true, row(B, A));
    private static final PlatformControls ZODIAC = new PlatformControls("zodiac", true,
            row(b(KEY_FIRE,"A"), b(KEY_SOFT_RIGHT,"B"), b(KEY_SOFT_LEFT,"C"), b('5',"D")),
            row(b('*',"L"), b('#',"R"), b('7',"Fn"), b('9',"Select"), b('0',"Home")));
    private static final PlatformControls NEWTON = new PlatformControls("newton", false,
            row(b(KEY_SOFT_RIGHT,"Esc"), b(KEY_FIRE,"Return")), row(b(32,"Space"), b(KEY_SOFT_LEFT,"Extras")));
    private static PlatformControls linuxPhone(String id) {
        return new PlatformControls(id, false,
                row(b(KEY_FIRE,"Enter"), b(KEY_SOFT_RIGHT,"Esc"), b(32,"Space")),
                row(b(KEY_SOFT_LEFT,"Ctrl"), b('*',"Shift"), b('#',"Alt")),
                row(b('y',"Y"), b('n',"N"), b('?',"?")),
                row(b(APP1,"KP Enter"), b('z',"Z"), b('x',"X")));
    }
    private static final PlatformControls MOTOMAGX = new PlatformControls("motomagx", true,
            row(b(KEY_SOFT_LEFT,"Soft L"), b(KEY_FIRE,"OK"), b(KEY_SOFT_RIGHT,"Soft R")),
            row(b(APP1,"Call"), b(32,"Side"), b(27,"End")),
            row(b('+',"Vol +"), b('-',"Vol −"), b(8,"C")),
            row(b('1',"1"), b('2',"2"), b('3',"3")), row(b('4',"4"), b('5',"5"), b('6',"6")),
            row(b('7',"7"), b('8',"8"), b('9',"9")), row(b('*',"*"), b('0',"0"), b('#',"#")));
    private static final PlatformControls MOTOEZX = new PlatformControls("motoezx", true,
            row(b(32,"Call"), b(KEY_FIRE,"OK"), b(KEY_SOFT_RIGHT,"End")),
            row(b('-', "−"), b('+', "+"), b(19,"Camera")));
    private static final PlatformControls MAEMO = linuxPhone("maemo"), HARMATTAN = linuxPhone("meego");
    private static final PlatformControls SAILFISH = new PlatformControls("sailfish", false,
            row(b(KEY_FIRE,"Enter"), b(KEY_SOFT_RIGHT,"Esc"), b(32,"Space")),
            row(b('y',"Y"), b('n',"N"), b('?',"?"), b('.', ".")),
            row(b('s',"S"), b('*',"Shift"), b(KEY_SOFT_LEFT,"Ctrl")));
    private static final PlatformControls COMMUNICATOR = new PlatformControls("nokiageos", false,
            row(b(KEY_FIRE,"Enter"), b(KEY_CLEAR,"⌫","Backspace"), b(' ',"Space")),
            row(b(KEY_SOFT_LEFT,"F1"), b('2',"F2"), b('3',"F3"), b(KEY_SOFT_RIGHT,"F4")),
            row(b('*',"Extras"), b('#',"Menu")));
    private static final PlatformControls PSION = new PlatformControls("psion", false,
            row(b(KEY_SOFT_RIGHT,"Esc"), b(KEY_FIRE,"Enter")), row(b(KEY_SOFT_LEFT,"Menu"), b(32,"Space")));
    private static final PlatformControls PICOPAD = new PlatformControls("picopad", true,
            row(b('3',"X"), b('1',"Y")), row(b(KEY_SOFT_RIGHT,"B"), b(KEY_FIRE,"A")));
    private static final PlatformControls PEW = new PlatformControls("pewpew", true, row(b(KEY_SOFT_RIGHT,"O"),b(KEY_FIRE,"X")));
    private static final PlatformControls PLAYDATE = new PlatformControls("playdate", true, row(B,A),
            row(b('*',"↶","Crank counterclockwise"), b('#',"↷","Crank clockwise")), row(b('7',"Dock","Dock or undock crank"),b('9',"Menu","Playdate system menu")));
    private static final PlatformControls LEAPSTER = new PlatformControls("leapster", true,
            row(b(KEY_FIRE,"A"), b(KEY_SOFT_RIGHT,"B")), row(b('9',"Pause"), b(KEY_SOFT_LEFT,"Hint"), b('7',"Home")));
    private static final PlatformControls VSMILE = new PlatformControls("vsmile", true,
            row(b(KEY_FIRE,"OK"), b('7',"Quit"), b('#',"Help"), b('9',"ABC")),
            row(b(KEY_SOFT_RIGHT,"🔴","Red"), b('5',"🟡","Yellow"), b(KEY_SOFT_LEFT,"🔵","Blue"), b('*',"🟢","Green")));
    private static final PlatformControls GAMECOM = new PlatformControls("gamecom", true,
            row(b(KEY_FIRE,"A"), b(KEY_SOFT_RIGHT,"B"), b(KEY_SOFT_LEFT,"C"), b('5',"D")),
            row(b('7',"Menu"), b('9',"Pause"), b('*',"Sound"), b(DELETE,"Reset")));
    private static final PlatformControls RZONE = new PlatformControls("rzone", true,
            row(b(KEY_FIRE,"A"), b(KEY_SOFT_RIGHT,"B"), b(KEY_SOFT_LEFT,"C"), b('5',"D")),
            row(b('7',"Select"), b('9',"Start"), b('#',"Pause")),
            row(b(DELETE,"On","Power on"), b('*',"Sound"), b(INSERT,"Off","Power off")));
    private static final PlatformControls TIGER = new PlatformControls("tigerlcd", true,
            row(b(KEY_UP,"Jump"), b(KEY_DOWN,"Fast"), b(KEY_FIRE,"Attack","Throw / Attack")),
            row(b('7',"Score","Max score"), b('9',"Start","Power on / Start"), b(KEY_SOFT_RIGHT,"Sound")),
            row(b(KEY_SOFT_LEFT,"Off","Power off"), b('5',"ACL","All clear")));
    private static final PlatformControls BALL = new PlatformControls("gamewatch-ball", true,
            row(b(KEY_FIRE,"Game A"), b(KEY_SOFT_RIGHT,"Game B")),
            row(b('7',"Time"), b(KEY_SOFT_LEFT,"ACL","All clear")));
    private static final PlatformControls WATCH = new PlatformControls("gamewatch", true,
            row(b(KEY_SOFT_LEFT,"X"), b('5',"Y"), b(KEY_SOFT_RIGHT,"B"), b(KEY_FIRE,"A")),
            row(b('*',"L1"), b('#',"R1"), b(DELETE,"L2"), b(INSERT,"R2")),
            row(b('7',"Select","Cycle cabinet controls"), b('9',"Start","Activate cabinet control")));
    private static final PlatformControls TAMA = new PlatformControls("tamagotchi", true,
            row(b(KEY_SOFT_LEFT, "A", "Select"), b(KEY_FIRE, "B", "Confirm / Clock"), b(KEY_SOFT_RIGHT, "C", "Cancel")));
    private static final PlatformControls BRICK = new PlatformControls("brick", true,
            row(b(KEY_FIRE, "Rotate"), b('9', "Start", "Start / Pause")),
            row(b('7', "Sound", "Sound on / off"), b(KEY_SOFT_RIGHT, "Power", "Power on / off")));
    // The console has a 3 × 4 switch matrix. An overlay exposes the switches used by its cartridge.
    private static final PlatformControls MICROVISION = new PlatformControls("microvision", true,
            row(b(KEY_SOFT_LEFT,"1"), b('5',"2"), b('7',"3")),
            row(b(KEY_SOFT_RIGHT,"4"), b('9',"5"), b(KEY_FIRE,"6")),
            row(b('*',"7"), b('#',"8"), b(DELETE,"9")),
            row(b(INSERT,"10"), b(F1,"11"), b(F2,"12")));
    private static final PlatformControls SUPER_BLOCKBUSTER = new PlatformControls("microvision", true,
            row(b(KEY_SOFT_RIGHT, "Speed"), b(KEY_FIRE, "Go")));
    private static final PlatformControls EPOCH = new PlatformControls("epoch", true,
            row(b(KEY_SOFT_LEFT, "1", "Button 1"), b('5', "2", "Button 2")),
            row(b(KEY_FIRE, "3", "Button 3"), b(KEY_SOFT_RIGHT, "4", "Button 4")), row(SELECT, START));
    private static final PlatformControls POKITTO = new PlatformControls("pokitto", true,
            row(null, A), row(B, null), row(b(KEY_SOFT_LEFT, "C"), b(KEY_CLEAR, "Flash")));
    private static final PlatformControls GAMEBUINO = new PlatformControls("gamebuino", true, row(b(KEY_SOFT_LEFT, "C"), null), row(A, B));
    private static final PlatformControls ARDUBOY = new PlatformControls("arduboy", true, row(A,B));
    private static final PlatformControls PICOSYSTEM = new PlatformControls("picosystem", true,
            row(b(KEY_SOFT_LEFT,"X")), row(b('3',"Y"), b(KEY_FIRE,"A")), row(b(KEY_SOFT_RIGHT,"B")));
    private static final PlatformControls HIPTOP = new PlatformControls("hiptop", true,
            row(b(KEY_SOFT_LEFT,"Menu"), b(KEY_SOFT_RIGHT,"Done")),
            row(b(KEY_FIRE,"Trackball"), b(KEY_CLEAR,"Cancel")),
            row(b('1',"L"), b('3',"R")), row(b('2',"Roll ↑"), b('8',"Roll ↓")));
    private static final PlatformControls BADA = new PlatformControls("bada", false, row(b(KEY_FIRE,"Touch")));
    private static final PlatformControls WP7 = new PlatformControls("wp7", false, row(b(KEY_FIRE,"Touch")));
    private static final PlatformControls IPHONE = new PlatformControls("iphone", false, row(b(KEY_FIRE,"Touch")));
    private static final PlatformControls CYBIKO = new PlatformControls("cybiko", true,
            row(b(KEY_FIRE,"Enter"),b(KEY_SOFT_RIGHT,"Esc"),b(KEY_SOFT_LEFT,"Select")),
            row(b('5',"Space"),b('7',"Tab"),b('9',"Menu")), row(b('*',"Shift"),b('#',"Help")),
            row(b(DELETE,"Del","Delete"),b(INSERT,"Ins","Insert"),b(F1,"F1"),b(F2,"F2")));
    private static final PlatformControls PORTFOLIO = new PlatformControls("portfolio", false,
            row(b(KEY_FIRE,"Enter"),b(KEY_SOFT_LEFT,"Space"),b(KEY_SOFT_RIGHT,"Esc")),
            row(b(KEY_CLEAR,"⌫","Backspace"),b('*',"Tab"),b('#',"F1")));
    private static final PlatformControls POCKET_PC = new PlatformControls("pocket_pc", false,
            row(b(KEY_FIRE,"Action"),b(KEY_SOFT_LEFT,"Space"),b(KEY_SOFT_RIGHT,"Esc")),
            row(b(KEY_CLEAR,"⌫","Backspace"),b('*',"Tab"),b('#',"Ctrl")),
            row(b(APP1,"App 1"),b(APP2,"App 2")), row(b(APP3,"App 3"),b(APP4,"App 4")));
    private static final PlatformControls PALM = new PlatformControls("palm", true,
            row(b(KEY_FIRE,"App 1"),b(KEY_SOFT_RIGHT,"App 2")),
            row(b(KEY_SOFT_LEFT,"App 3"),b('5',"App 4")),row(b('9',"Select")));
    private static final PlatformControls PALM_CLASSIC = new PlatformControls("palm_classic", true,
            row(b(KEY_FIRE,"App 1"),b(KEY_SOFT_RIGHT,"App 2")),
            row(b(KEY_SOFT_LEFT,"App 3"),b('5',"App 4")));
    private static final PlatformControls ADOBE_FLASH = new PlatformControls("adobeflash", true,
            row(b(KEY_FIRE,"Space"), b(KEY_SOFT_LEFT,"Enter"), b(KEY_SOFT_RIGHT,"Click")),
            row(b('w',"W"), b('a',"A"), b('s',"S"), b('d',"D")),
            row(b('z',"Z"), b('x',"X"), b('c',"C"), b(KEY_CLEAR,"Esc")), row(b(APP1,"Mouse","Toggle mouse cursor")));
    private static final PlatformControls FLASH = new PlatformControls("flash", false,
            row(b(KEY_FIRE,"Enter"),b(KEY_CLEAR,"⌫","Backspace")),
            row(b(KEY_SOFT_LEFT,"PgUp","Page Up"),b(KEY_SOFT_RIGHT,"PgDn","Page Down")));
    private static final PlatformControls WEBOS_PDK = new PlatformControls("webos-pdk", true,
            row(b(KEY_FIRE,"Enter"), b(KEY_SOFT_RIGHT,"Esc"), b(32,"Space")),
            row(b(KEY_SOFT_LEFT,"Ctrl"), b('#',"Alt"), b('*',"Shift")), row(b('b',"B"), b('.',".")));
    private static final PlatformControls WEBOS = new PlatformControls("webos", false,
            row(b(KEY_FIRE,"Enter"),b(KEY_SOFT_LEFT,"Space"),b(KEY_SOFT_RIGHT,"Esc")));
    private static final PlatformControls MAKECODE = new PlatformControls("makecode", true, row(B,A), row(b(KEY_SOFT_LEFT,"Menu")));
    private static final PlatformControls CASIO = new PlatformControls("casio", true,
            row(b('a',"F1"), b('b',"F2"), b('c',"F3")), row(b('d',"F4"), b('e',"F5"), b('f',"F6")),
            row(b(KEY_CLEAR,"Shift"), b('*',"Alpha"), b('#',"Optn")),
            row(b('7',"7"), b('8',"8"), b('9',"9"), b(KEY_SOFT_LEFT,"Menu")),
            row(b('4',"4"), b('5',"5"), b('6',"6"), b(KEY_SOFT_RIGHT,"Exit")),
            row(b('1',"1"), b('2',"2"), b('3',"3"), b('0',"0")), row(b(KEY_FIRE,"EXE")));
    private static final PlatformControls PRIZM = new PlatformControls("prizm", true, CASIO.rows);
    private static final PlatformControls TINY_ARCADE = new PlatformControls("tinyarcade", true, row(b(KEY_SOFT_RIGHT, "1"), b(KEY_FIRE, "2")));
    private static final PlatformControls META = new PlatformControls("gamebuinometa", true, row(b('9', "Menu"), b('7', "Home")), row(A, B));
    private static final PlatformControls BB10 = new PlatformControls("bb10", false, row(b(KEY_FIRE,"Enter")));
    private static final PlatformControls TIZEN = new PlatformControls("tizen", false,
            row(b(KEY_FIRE,"Enter"),b(KEY_SOFT_LEFT,"Menu"),b(KEY_SOFT_RIGHT,"Back")));
    private static final PlatformControls FIREFOX = new PlatformControls("firefox", false,
            row(b(KEY_FIRE,"Enter"),b(KEY_CLEAR,"⌫","Backspace")),
            row(b(KEY_SOFT_LEFT,"Soft L","Soft Left"),b(KEY_SOFT_RIGHT,"Soft R","Soft Right")));

    private static PlatformControls phone(String engine, boolean calls) {
        Button[] special = calls ? row(b(KEY_SEND,"Call"), b(KEY_CLEAR,"CLR","Clear"), b(KEY_END,"End")) : row(b(KEY_CLEAR,"⌫","Backspace"));
        return new PlatformControls(engine, false,
                row(b(KEY_SOFT_LEFT,"L","Soft Left"), b(KEY_FIRE,"OK"), b(KEY_SOFT_RIGHT,"R","Soft Right")),
                row(b('1',"1"),b('2',"2"),b('3',"3")), row(b('4',"4"),b('5',"5"),b('6',"6")),
                row(b('7',"7"),b('8',"8"),b('9',"9")), row(b('*',"*"),b('0',"0"),b('#',"#")), special);
    }
    private static final PlatformControls WIPI = phone("wipi", true), GNEX = phone("gnex", true), BLACKBERRY = phone("blackberry", true), PMB = phone("pmb887x", true), KEYPAD = phone("keypad", false);
    public int analogSticks() {
        if (this == ZEEBO) return 2;
        return this == CAANOO || this == ZODIAC ? 1 : 0;
    }
    public boolean hasKey(int code) { return find(code) != null; }
    public boolean phoneKeypad() { return this == WIPI || this == BLACKBERRY || this == PMB || this == GNEX || this == KEYPAD; }

    public static PlatformControls forEngine(String engine) {
        if (engine == null) return null;
        switch (engine) {
            case "arduboy": return ARDUBOY;
            case "espboy": return ESPBOY;
            case "thumby_color": return THUMBY_COLOR;
            case "thumby": return THUMBY;
            case "zodiac": return ZODIAC;
            case "newton": return NEWTON;
            case "motomagx": return MOTOMAGX;
            case "motoezx": return MOTOEZX;
            case "maemo": return MAEMO;
            case "sailfish": return SAILFISH;
            case "meego": return HARMATTAN;
            case "nokiageos": return COMMUNICATOR;
            case "psion": return PSION;
            case "picopad": return PICOPAD;
            case "pewpew": return PEW;
            case "playdate": return PLAYDATE;
            case "leapster": return LEAPSTER;
            case "vsmile": return VSMILE;
            case "gamecom": return GAMECOM;
            case "rzone": return RZONE;
            case "tigerlcd": return TIGER;
            case "gamewatch": return WATCH;
            case "gamewatch-ball": return BALL;
            case "tamagotchi": return TAMA;
            case "brick": return BRICK;
            case "microvision": return MICROVISION;
            case "microvision-sprblock": return SUPER_BLOCKBUSTER;
            case "epoch": return EPOCH;
            case "pokitto": return POKITTO;
            case "gamebuino": return GAMEBUINO;
            case "picosystem": return PICOSYSTEM;
            case "hiptop": return HIPTOP;
            case "bada": return BADA;
            case "wp7": return WP7;
            case "iphone": return IPHONE;
            case "pmb887x": return PMB;
            case "blackberry": return BLACKBERRY;
            case "gnex": return GNEX;
            case "wipi": return WIPI;
            case "caanoo": return CAANOO;
            case "wiz": return WIZ;
            case "gp2x": return GP2X;
            case "zeebo": return ZEEBO;
            case "brew": case "mre": case "kaios": return KEYPAD;
            case "explorer": return EXPLORER;
            case "didj": return DIDJ;
            case "zaurus": return ZAURUS;
            case "zune": return ZUNE;
            case "nspire": return NSPIRE;
            case "wqx": return WQX;
            case "bbk": return BBK;
            case "lavax": return LAVA;
            case "spmp8000": return SPMP;
            case "piece": case "supervision": case "megaduck": case "gamate": case "gameking": case "hartung": return TWO_BUTTON;
            case "gp32": return GP32;
            case "dingoo": return DINGOO;
            case "gizmondo": return GIZMONDO;
            case "cybiko": return CYBIKO;
            case "portfolio": return PORTFOLIO;
            case "pocketpc": return POCKET_PC;
            case "palm": return PALM;
            case "palm-classic": return PALM_CLASSIC;
            case "adobeflash": return ADOBE_FLASH;
            case "flash": return FLASH;
            case "webos": return WEBOS;
            case "webos-pdk": return WEBOS_PDK;
            case "makecode": return MAKECODE;
            case "casio": return CASIO;
            case "prizm": return PRIZM;
            case "tinyarcade": return TINY_ARCADE;
            case "gamebuinometa": return META;
            case "bb10": return BB10;
            case "tizen": return TIZEN;
            case "firefox": return FIREFOX;
            default: return null;
        }
    }

    java.util.List<Button> buttons() {
        java.util.List<Button> result = new java.util.ArrayList<>();
        for (Button direction : DIRECTIONS) if (supportsDirection(direction.code)) result.add(direction);
        for (Button[] row : rows) for (Button button : row) if (button != null) result.add(button);
        return result;
    }
    /** This player accepts only a center tap and controller touch zones. */
    boolean touchOnly() { return this == WP7; }

    boolean supportsDirection(int code) { if (touchOnly() || this == TAMA || this == TIGER) return false;
        if (this == BALL || this == MICROVISION || this == SUPER_BLOCKBUSTER) return code == KEY_LEFT || code == KEY_RIGHT;
        return this != PALM_CLASSIC || code == KEY_UP || code == KEY_DOWN; }
    public static boolean extraCode(int code) {
        return code == KEY_CLEAR || code == KEY_SEND || code == KEY_END || code >= APP1 && code <= APP4
                || code >= DELETE && code <= F2 || BLACKBERRY.hasKey(code) || LAVA.hasKey(code);
    }
    public static android.util.SparseIntArray resolveMappings(PlatformControls platform, android.util.SparseIntArray overrides) {
        android.util.SparseIntArray map = javax.microedition.lcdui.keyboard.KeyMapper.resolveMappings(overrides);
        if (platform == ZODIAC) {
            // Both the library editor and the runner must start from the same controls.
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, '9');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_SELECT, '7');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L2, '*');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R2, '#');
        }
        if (platform == EXPLORER) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, KEY_SOFT_LEFT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, '*');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, '#');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_SELECT, '7');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, '9');
        }
        if (platform == ZUNE) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_CLEAR);
        }
        if (platform == NSPIRE) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, APP1);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, APP2);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, APP4);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, APP3);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, F2);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, F1);
        }
        if (platform == MOTOMAGX) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, 27);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, 32);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, APP1);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, KEY_SOFT_LEFT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, KEY_SOFT_RIGHT);
        }
        if (platform == MOTOEZX) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, 32);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, 19);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, '-');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, '+');
        }
        if (platform == MAEMO || platform == HARMATTAN || platform == SAILFISH || platform == WEBOS_PDK) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, platform == MAEMO ? APP1 : KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, KEY_SOFT_LEFT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, 32);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, '*');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, '#');
        }
        if (platform == LAVA) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, 32);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, 280);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, 281);
        }
        if (platform == HIPTOP) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, KEY_SOFT_LEFT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, KEY_CLEAR);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, '1');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, '3');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L2, '2');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R2, '8');
        }
        if (platform == WEBOS_PDK) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L2, 'b');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R2, '.');
        }
        if (platform == COMMUNICATOR) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, KEY_SOFT_LEFT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, ' ');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, '2');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, '3');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, '*');
        }
        if (platform == PSION || platform == NEWTON) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, 32);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, KEY_SOFT_LEFT);
        }
        if (platform == ADOBE_FLASH) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, 'x');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_SELECT, APP1);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, 'z');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, KEY_SOFT_LEFT);
        }
        if (platform == CASIO || platform == PRIZM) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, KEY_CLEAR);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, '*');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, 'a');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, 'b');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, KEY_SOFT_LEFT);
        }
        if (platform == TINY_ARCADE) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
        }
        if (platform == META) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, '9');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_SELECT, '7');
        }
        if (platform == PICOSYSTEM) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, KEY_SOFT_LEFT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, '3');
        }
        if (platform == GP2X || platform == WIZ || platform == CAANOO) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, KEY_SOFT_LEFT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, '5');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, '*');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, '#');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_SELECT, '7');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, '9');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_THUMBL, F1);
        }
        if (platform == CAANOO) putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L2, DELETE);
        if (platform == ZEEBO) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L2, DELETE);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R2, INSERT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_THUMBL, F1);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_THUMBR, F2);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_SELECT, '7');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, '9');
        }
        if (platform == PICOPAD) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, '3');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, '1');
        }
        if (platform == MAKECODE) putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, KEY_SOFT_LEFT);
        if (platform == ESPBOY) putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_SELECT, '7');
        if (platform == THUMBY_COLOR || platform == ESPBOY) {
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_START, '9');
        }
        if (platform == GIZMONDO) {
            // Match the face positions of a standard Android controller.
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_X, '*');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_Y, KEY_SOFT_LEFT);
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_L1, '#');
            putDefault(map, overrides, android.view.KeyEvent.KEYCODE_BUTTON_R1, KEY_CLEAR);
        }
        return map;
    }
    private static void putDefault(android.util.SparseIntArray map, android.util.SparseIntArray overrides, int source, int target) {
        if (overrides == null || overrides.indexOfKey(source) < 0) map.put(source, target);
    }

    private static Button[] letters(String keys) {
        Button[] result = new Button[keys.length()];
        for (int i = 0; i < result.length; i++) {
            char key = keys.charAt(i);
            result[i] = b(key, Character.toString(Character.toUpperCase(key)));
        }
        return result;
    }
    private static final Button[][] BLACKBERRY_KEYS = {
            letters("qwertyuiop"), letters("asdfghjkl"), letters("zxcvbnm"), row(b(32,"Space"), b(10,"Enter"))
    };
    private static final Button[][] LAVA_KEYS = {
            letters("qwertyuiop"), letters("sdfghjkl"), letters("zxcv"), letters("0123456789"),
            row(b(282,"F1"), b(283,"F2"), b(284,"F3"), b(285,"F4"), b(286,"F5"), b(287,"F6"), b(304,"Shift"))
    };
    private Button[][] keyboardRows() {
        if (this == LAVA) return LAVA_KEYS;
        if (this == BLACKBERRY) return BLACKBERRY_KEYS;
        return null;
    }
    Button[][] mappingRows() {
        Button[][] keyboard = keyboardRows();
        if (keyboard == null) return rows;
        Button[][] all = java.util.Arrays.copyOf(rows, rows.length + keyboard.length);
        System.arraycopy(keyboard, 0, all, rows.length, keyboard.length);
        return all;
    }
    Button find(int code) {
        for (Button direction : DIRECTIONS) if (direction.code == code && supportsDirection(code)) return direction;
        for (Button[] row : rows) for (Button button : row)
            if (button != null && button.code == code) return button;
        Button[][] keyboard = keyboardRows();
        if (keyboard != null)
            for (Button[] row : keyboard) for (Button button : row)
                if (button.code == code) return button;
        return null;
    }
    Button binding(int code) {
        Button direct = find(code);
        if (direct != null) return direct;
        if (retro) {
            switch (code) {
                case '2': return find(KEY_UP);
                case '8': return find(KEY_DOWN);
                case '4': return find(KEY_LEFT);
                case '6': return find(KEY_RIGHT);
                case '1': return find(KEY_SOFT_LEFT);
                case '0': return find(KEY_SOFT_RIGHT);
                case '3': return find('5');
                case KEY_CLEAR: return find('7');
                case KEY_SEND: return find('9');
            }
        } else if (this == GIZMONDO) {
            switch (code) {
                case '5': return find(KEY_FIRE);
                case '1': return find(KEY_SOFT_LEFT);
                case '3': return find(KEY_SOFT_RIGHT);
                case '7': return find('*');
            }
        }
        return null;
    }
    public static String[] layoutNames(ProfileModel p, android.content.Context context) {
        String[] original = context.getResources().getStringArray(ru.playsoftware.j2meloader.R.array.game_native_touch_layouts);
        if (p.platformControls == null) return original;
        return new String[]{context.getString(ru.playsoftware.j2meloader.R.string.edit_platform_buttons), original[1], original[0], original[2]};
    }
    public static int layoutChoice(ProfileModel p) {
        if (p.touchLayout != null && p.touchLayout == TouchDeck.GAMEPAD) return 1;
        if (p.touchLayout != null && p.touchLayout == TouchDeck.SPLIT) return p.platformControls == null ? 2 : 3;
        return p.platformControls != null && p.forcePhoneKeypad ? 2 : 0;
    }
    public static void selectLayout(ProfileModel p, int index) {
        int splitIndex = p.platformControls == null ? 2 : 3;
        p.touchLayout = index == splitIndex ? TouchDeck.SPLIT : index == 1 ? TouchDeck.GAMEPAD : TouchDeck.PHONE;
        p.forcePhoneKeypad = p.platformControls != null && index == 2;
    }
}
