// SPDX-License-Identifier: GPL-3.0-only
using Dorado.Containers;
using Dorado.Platform;
using Dorado.Platform.Desktop.Software;
using Dorado.Runtime;
using System.Runtime.InteropServices.JavaScript;
using System.Runtime.Versioning;

[SupportedOSPlatform("browser")]
internal sealed partial class Program : IInputSource
{
    [JSImport("blit", "handheld")]
    private static partial void Blit(int dst, int width, int height, int src, int stride, int sx, int sy, int sw, int sh,
        double x, double y, double ox, double oy, double scaleX, double scaleY, double angle, int tint, int flips);

    private static unsafe void Draw(Rgba32[] dst, int width, int height, Rgba32[] src, int stride, int rows, in SpriteDrawRequest r)
    {
        int sx = r.HasSource ? r.SourceX : 0, sy = r.HasSource ? r.SourceY : 0;
        int sw = r.HasSource ? r.SourceWidth : stride, sh = r.HasSource ? r.SourceHeight : rows;
        if (sx < 0 || sy < 0 || sw <= 0 || sh <= 0 || sw > stride - sx || sh > rows - sy) return;
        fixed (Rgba32* output = dst, input = src)
            Blit((int)output, width, height, (int)input, stride, sx, sy, sw, sh, r.X, r.Y, r.OriginX, r.OriginY,
                r.ScaleX, r.ScaleY, r.Rotation, (int)r.Tint.ToPacked(), (r.FlipX ? 1 : 0) | (r.FlipY ? 2 : 0));
    }

    [JSImport("input", "handheld")]
    private static partial int Input(int slot);
    [JSImport("poll", "handheld")]
    private static partial void Poll();
    [JSImport("present", "handheld")]
    private static partial void Present(int pointer, int width, int height, int rotation);
    [JSImport("sound", "handheld")]
    private static partial void Sound(int voice, byte[] format, byte[] samples, double volume, double pitch, double pan, bool loop);
    [JSImport("control", "handheld")]
    private static partial void Control(int voice, string action);
    private static void Main() {}
    public InputSnapshot Snapshot(long frame)
    {
        int keys = Input(0);
        var touches = new List<TouchPoint>();
        for (int i = 0; i < 2; i++)
        {
            int slot = 1 + i * 3, phase = Input(slot);
            if (phase != 0) touches.Add(new TouchPoint(Input(11 + i), Input(slot + 1), Input(slot + 2), (TouchState)phase, 1));
        }
        return new InputSnapshot {
            TiltX = Input(8) / 1000f, TiltY = Input(9) / 1000f, TiltZ = Input(10) / 1000f,
            Touches = touches, ButtonA = (keys & 1) != 0, ButtonBack = (keys & 2) != 0,
            ButtonStart = (keys & 4) != 0, DPadUp = (keys & 8) != 0, DPadDown = (keys & 16) != 0,
            LeftStickX = ((keys & 64) != 0 ? 1 : 0) - ((keys & 32) != 0 ? 1 : 0),
            LeftStickY = ((keys & 8) != 0 ? 1 : 0) - ((keys & 16) != 0 ? 1 : 0)
        };
    }

    [JSExport]
    public static unsafe void Play(byte[] cabinet)
    {
        var package = CcgameReader.Read(cabinet);
        PlatformHost.BeforeUpdate = () => {
            Poll();
            int percent = Input(13);
            PlatformHost.BatteryPercent = percent < 0 ? null : percent;
            PlatformHost.BatteryCharging = Input(14) != 0;
        };
        PlatformHost.StorageRoot = "/saves";
        Microsoft.Xna.Framework.Audio.SoundEffect.Playback = (v, e, gain, pitch, pan, loop) =>
            Sound(v, e.Format, e.Pcm, gain, pitch, pan, loop);
        Microsoft.Xna.Framework.Audio.SoundEffect.Control = Control;
        var renderer = new SoftwareGraphicsBackend(272, 480) { HostBlit = Draw };
        ZuneAppRunner.Run(package, new ZuneRunOptions {
            Graphics = renderer, Input = new Program(), RunForever = true,
            OnFrameRendered = frame => {
                fixed (Rgba32* pointer = renderer.DisplayPixels) Present((int)pointer, renderer.Width, renderer.Height, renderer.DisplayRotation);
            }
        });
    }
}
