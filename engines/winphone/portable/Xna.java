// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Assembly.GAME;
import static io.github.eriark.abyssme.wp7.runtime.Assembly.XNA;
import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;

/** A fixed-step Game loop and explicit implementations of the supported framework calls. */
final class Xna implements Closeable {
    interface Host {
        boolean present(Screen screen);
        boolean play(Xap.Sound sound);
    }

    private static final String MANAGER = XNA + "GraphicsDeviceManager.";
    private static final String GRAPHICS = XNA + "Graphics.";
    private static final String CONTENT = XNA + "Content.ContentManager.";
    private static final String TOUCH = XNA + "Input.Touch.";
    private static final String SETTINGS = "System.IO.IsolatedStorage.IsolatedStorageSettings.";
    private final Xap packageFile;
    private final Settings settings;
    private final Host host;
    private final Interpreter vm;
    private final Assembly.Method update, draw;
    private Touches.Contact[] points = new Touches.Contact[0];
    private boolean paused = true, failed, saveRequested, closed, playedSound;
    private long total;
    private long frames = Long.getLong("abyssme.wp7.frames", 0L);
    final Screen screen = new Screen();
    final Touches touches = new Touches();
    final Object time = new Object();
    long interval = 333333;
    boolean exited;

    Xna(File game, Host host) throws IOException {
        this.host = host;
        packageFile = new Xap(game);
        try {
            Assembly assembly = packageFile.entry();
            settings = new Settings(game.getParentFile());
            vm = new Interpreter(assembly, this);
            update = assembly.find("Update", 1, true);
            draw = assembly.find("Draw", 1, true);
            vm.start();
            vm.invoke(assembly.find(".cctor", 0, false));
            vm.invoke(assembly.find(".ctor", 0, true));
            vm.invoke(assembly.find("Initialize", 0, false));
            screen.allocate();
            vm.invoke(assembly.find("LoadContent", 0, false));
        } catch (IOException | RuntimeException error) {
            packageFile.close();
            throw error;
        }
    }

    synchronized void resume() { paused = false; }

    synchronized void pause() throws IOException {
        paused = true;
        touches.clear();
        if (!failed && !closed && total != 0) settings.save();
    }

    synchronized boolean frame() throws IOException {
        if (paused || exited || closed || failed) return false;
        try {
            points = touches.snapshot();
            playedSound = false;
            total += interval;
            vm.start();
            screen.start();
            vm.invoke(update);
            if (!exited) vm.invoke(draw);
            screen.finish();
            // A failed Update or Draw must not replace a previous good save.
            if (saveRequested || exited) {
                settings.save();
                saveRequested = false;
            }
            if (exited || !host.present(screen)) return false;
            System.setProperty("abyssme.wp7.frames", Long.toString(++frames));
            return true;
        } catch (IOException | RuntimeException error) {
            failed = true;
            throw error;
        }
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        try { pause(); }
        finally {
            closed = true;
            packageFile.close();
        }
    }

    Object field(String name, Object receiver) {
        switch (name) {
            case XNA + "Vector2.X": return ((Touches.Point) receiver).x;
            case XNA + "Vector2.Y": return ((Touches.Point) receiver).y;
            case XNA + "Rectangle.X": return ((Screen.Rect) receiver).x;
            case XNA + "Rectangle.Y": return ((Screen.Rect) receiver).y;
            case XNA + "Rectangle.Width": return ((Screen.Rect) receiver).width;
            case XNA + "Rectangle.Height": return ((Screen.Rect) receiver).height;
            default: throw new IllegalArgumentException("Unsupported XNA field " + name);
        }
    }

    /** Replace the value in the addressed slot. Other copies of the struct stay unchanged. */
    Object withField(String name, Object receiver, Object value) {
        if (name.equals(XNA + "Vector2.X") || name.equals(XNA + "Vector2.Y")) {
            Touches.Point p = receiver == null ? new Touches.Point(0, 0) : (Touches.Point) receiver;
            return name.endsWith(".X") ? new Touches.Point((Float) value, p.y) :
                    new Touches.Point(p.x, (Float) value);
        }
        Screen.Rect r = receiver == null ? new Screen.Rect(0, 0, 0, 0) : (Screen.Rect) receiver;
        switch (name) {
            case XNA + "Rectangle.X": return new Screen.Rect((Integer) value, r.y, r.width, r.height);
            case XNA + "Rectangle.Y": return new Screen.Rect(r.x, (Integer) value, r.width, r.height);
            case XNA + "Rectangle.Width": return new Screen.Rect(r.x, r.y, (Integer) value, r.height);
            case XNA + "Rectangle.Height": return new Screen.Rect(r.x, r.y, r.width, (Integer) value);
            default: throw new IllegalArgumentException("Unsupported writable XNA field " + name);
        }
    }

    private static int component(int channel) { return Math.max(0, Math.min(255, channel)); }

    Object call(Assembly.Method method, Object self, Object[] p) throws IOException {
        String name = method.owner + "." + method.name;
        // Include arity so a different overload cannot silently change the meaning of a call.
        switch (name + "/" + p.length) {
            case GAME + "..ctor/0":
            case GAME + ".Initialize/0":
            case GAME + ".LoadContent/0":
            case GAME + ".Update/1":
            case GAME + ".Draw/1": return null;
            case GAME + ".get_IsActive/0": return paused ? 0 : 1;
            case GAME + ".get_GraphicsDevice/0": return screen;
            case GAME + ".get_Content/0": return packageFile;
            case GAME + ".get_TargetElapsedTime/0": return interval;
            case GAME + ".set_TargetElapsedTime/1":
                interval = (Long) p[0];
                require(interval >= 160000 && interval <= 10000000, "Unsupported XNA tick rate");
                return null;
            case GAME + ".Exit/0": exited = true; return null;
            case XNA + "GameTime.get_ElapsedGameTime/0": return interval;
            case XNA + "GameTime.get_TotalGameTime/0": return total;
            case XNA + "GameTime.get_IsRunningSlowly/0": return 0;
            case "System.TimeSpan.FromTicks/1": return p[0];
            case "System.TimeSpan.FromMilliseconds/1": return Math.round((Double) p[0] * 10000);
            case "System.TimeSpan.get_Ticks/0": return self;
            case "System.TimeSpan.get_TotalSeconds/0": return (Long) self / 10000000.0;
            case "System.TimeSpan.get_TotalMilliseconds/0": return (Long) self / 10000.0;
            case MANAGER + ".ctor/1": return screen;
            case MANAGER + "set_IsFullScreen/1":
            case MANAGER + "set_SupportedOrientations/1": return null;
            case MANAGER + "set_PreferredBackBufferWidth/1":
                require(screen.pixels == null, "Runtime resizing is not supported");
                screen.width = (Integer) p[0];
                return null;
            case MANAGER + "set_PreferredBackBufferHeight/1":
                require(screen.pixels == null, "Runtime resizing is not supported");
                screen.height = (Integer) p[0];
                return null;
            case MANAGER + "get_PreferredBackBufferWidth/0":
            case GRAPHICS + "Viewport.get_Width/0": return screen.width;
            case MANAGER + "get_PreferredBackBufferHeight/0":
            case GRAPHICS + "Viewport.get_Height/0": return screen.height;
            case MANAGER + "get_GraphicsDevice/0":
            case GRAPHICS + "GraphicsDevice.get_Viewport/0": return screen;
            case GRAPHICS + "GraphicsDevice.Clear/1": screen.clear((Integer) p[0]); return null;
            case CONTENT + "set_RootDirectory/1": packageFile.root = (String) p[0]; return null;
            case CONTENT + "get_RootDirectory/0": return packageFile.root;
            case CONTENT + "Load/1": {
                Object asset = packageFile.load((String) p[0]);
                String type = asset instanceof Xap.Sound ? XNA + "Audio.SoundEffect" : GRAPHICS + "Texture2D";
                require(type.equals(method.typeArgument), "The XNB reader does not match Content.Load");
                return asset;
            }
            case GRAPHICS + "Texture2D..ctor/3":
                return packageFile.createTexture((Integer) p[1], (Integer) p[2]);
            case GRAPHICS + "Texture2D.SetData/1": {
                require((XNA + "Color").equals(method.typeArgument), "Expected Color texture data");
                int[] colors = ((Interpreter.Values) p[0]).contents(method.typeArgument);
                int[] pixels = ((Xap.Texture) self).pixels;
                require(colors.length == pixels.length, "Incorrect texture data size");
                vm.transfer(colors.length);
                System.arraycopy(colors, 0, pixels, 0, colors.length);
                return null;
            }
            case GRAPHICS + "Texture2D.get_Width/0": return ((Xap.Texture) self).width;
            case GRAPHICS + "Texture2D.get_Height/0": return ((Xap.Texture) self).height;
            case GRAPHICS + "SpriteBatch..ctor/1": return screen;
            case GRAPHICS + "SpriteBatch.Begin/0": screen.begin(); return null;
            case GRAPHICS + "SpriteBatch.End/0": screen.end(); return null;
            case GRAPHICS + "SpriteBatch.Draw/3":
                screen.draw((Xap.Texture) p[0], p[1], (Integer) p[2]);
                return null;
            case XNA + "Audio.SoundEffect.Play/0":
            case XNA + "Audio.SoundEffect.Play/3": {
                if (playedSound || paused) return 0;
                playedSound = true;
                Xap.Sound effect = (Xap.Sound) self;
                if (p.length == 3) effect = effect.adjusted((Float) p[0], (Float) p[1], (Float) p[2]);
                return host.play(effect) ? 1 : 0;
            }
            case XNA + "MathHelper.Clamp/3": return Math.max((Float) p[1], Math.min((Float) p[0], (Float) p[2]));
            case XNA + "Vector2..ctor/2": return new Touches.Point((Float) p[0], (Float) p[1]);
            case XNA + "Vector2.get_Zero/0": return new Touches.Point(0, 0);
            case XNA + "Rectangle..ctor/4":
                return new Screen.Rect((Integer) p[0], (Integer) p[1], (Integer) p[2], (Integer) p[3]);
            case XNA + "Rectangle.Contains/2": {
                Screen.Rect r = (Screen.Rect) self;
                int x = (Integer) p[0], y = (Integer) p[1];
                return x >= r.x && y >= r.y && x < r.x + r.width && y < r.y + r.height ? 1 : 0;
            }
            case XNA + "Rectangle.Intersects/1": {
                Screen.Rect a = (Screen.Rect) self, b = (Screen.Rect) p[0];
                return a.x < (long) b.x + b.width && b.x < (long) a.x + a.width &&
                        a.y < (long) b.y + b.height && b.y < (long) a.y + a.height ? 1 : 0;
            }
            case XNA + "Color..ctor/3":
            case XNA + "Color..ctor/4":
                return (p.length == 4 ? component((Integer) p[3]) : 255) << 24 |
                        component((Integer) p[0]) << 16 | component((Integer) p[1]) << 8 | component((Integer) p[2]);
            case XNA + "Color.get_CornflowerBlue/0": return 0xff6495ed;
            case XNA + "Color.get_White/0": return -1;
            case XNA + "Color.get_Black/0": return 0xff000000;
            case XNA + "Color.get_Red/0": return 0xffff0000;
            case XNA + "Color.get_Green/0": return 0xff008000;
            case XNA + "Color.get_Blue/0": return 0xff0000ff;
            case XNA + "Color.get_Yellow/0": return 0xffffff00;
            case XNA + "Color.get_Orange/0": return 0xffffa500;
            case XNA + "Color.get_Transparent/0": return 0;
            case TOUCH + "TouchPanel.GetState/0": return points;
            case TOUCH + "TouchCollection.get_Count/0": return ((Touches.Contact[]) self).length;
            case TOUCH + "TouchCollection.get_Item/1": return ((Touches.Contact[]) self)[(Integer) p[0]];
            case TOUCH + "TouchLocation.get_Id/0": return ((Touches.Contact) self).id;
            case TOUCH + "TouchLocation.get_State/0": return ((Touches.Contact) self).state;
            case TOUCH + "TouchLocation.get_Position/0": return ((Touches.Contact) self).position;
            // The Android Back button belongs to the shared game menu.
            case XNA + "Input.GamePad.GetState/1":
            case XNA + "Input.GamePadState.get_Buttons/0": return this;
            case XNA + "Input.GamePadButtons.get_Back/0": return 0;
            case SETTINGS + "get_ApplicationSettings/0": return settings;
            case SETTINGS + "Contains/1": return settings.contains((String) p[0]) ? 1 : 0;
            case SETTINGS + "get_Item/1": return settings.get((String) p[0]);
            case SETTINGS + "Add/2":
                require(!settings.contains((String) p[0]), "Duplicate XNA setting");
                settings.put((String) p[0], p[1]);
                return null;
            case SETTINGS + "set_Item/2": settings.put((String) p[0], p[1]); return null;
            case SETTINGS + "Save/0": saveRequested = true; return null;
            default: throw new IllegalArgumentException("Unsupported XNA call " + name + " (" + p.length + ")");
        }
    }
}
