// SPDX-License-Identifier: GPL-3.0-only
// Original compile-time declarations. The XAP contains none of this assembly.
using System;
using Microsoft.Xna.Framework.Content;
using Microsoft.Xna.Framework.Graphics;

[assembly: System.Reflection.AssemblyVersion("4.0.0.0")]

namespace Microsoft.Xna.Framework
{
    public abstract class Game
    {
        public GameWindow Window { get { throw new NotSupportedException(); } }
        public GraphicsDevice GraphicsDevice { get { throw new NotSupportedException(); } }
        public ContentManager Content { get { throw new NotSupportedException(); } }
        public TimeSpan TargetElapsedTime { get; set; }
        public void Exit() { throw new NotSupportedException(); }
        protected virtual void Initialize() {}
        protected virtual void LoadContent() {}
        protected virtual void UnloadContent() {}
        protected virtual void Update(GameTime time) {}
        protected virtual void Draw(GameTime time) {}
    }

    public sealed class GameWindow
    {
        public Rectangle ClientBounds { get { throw new NotSupportedException(); } }
    }

    public sealed class GameTime
    {
        public TimeSpan ElapsedGameTime { get { throw new NotSupportedException(); } }
        public TimeSpan TotalGameTime { get { throw new NotSupportedException(); } }
    }

    public sealed class GraphicsDeviceManager
    {
        public GraphicsDeviceManager(Game game) {}
        public bool IsFullScreen { get; set; }
        public int PreferredBackBufferWidth { get; set; }
        public int PreferredBackBufferHeight { get; set; }
    }

    public struct Color
    {
        public Color(int r, int g, int b) {}
        public static Color White { get { throw new NotSupportedException(); } }
        public static Color AntiqueWhite { get { throw new NotSupportedException(); } }
        public static Color Black { get { throw new NotSupportedException(); } }
        public static Color DarkRed { get { throw new NotSupportedException(); } }
        public static Color Yellow { get { throw new NotSupportedException(); } }
    }

    public struct Point
    {
        public int X, Y;
        public Point(int x, int y) { X = x; Y = y; }
    }

    public struct Vector2
    {
        public float X, Y;
        public Vector2(float x, float y) { X = x; Y = y; }
        public static Vector2 Zero { get { throw new NotSupportedException(); } }
    }

    public struct Rectangle
    {
        public int X, Y, Width, Height;
        public Rectangle(int x, int y, int width, int height)
        {
            X = x;
            Y = y;
            Width = width;
            Height = height;
        }
        public bool Intersects(Rectangle other) { throw new NotSupportedException(); }
    }

    public static class MathHelper
    {
        public static float Clamp(float value, float min, float max) { throw new NotSupportedException(); }
    }

    public enum PlayerIndex { One }
}

namespace Microsoft.Xna.Framework.GamerServices { public static class Guide {} }
namespace Microsoft.Xna.Framework.Media { public static class MediaPlayer {} }

namespace Microsoft.Xna.Framework.Content
{
    public class ContentManager
    {
        public string RootDirectory { get; set; }
        public virtual T Load<T>(string name) { throw new NotSupportedException(); }
    }
}

namespace Microsoft.Xna.Framework.Graphics
{
    public sealed class GraphicsDevice
    {
        public void Clear(Color color) { throw new NotSupportedException(); }
    }

    public sealed class Texture2D
    {
        public Texture2D(GraphicsDevice device, int width, int height) {}
        public void SetData<T>(T[] data) where T : struct { throw new NotSupportedException(); }
    }

    public enum SpriteSortMode { FrontToBack = 4 }
    public enum SpriteEffects { None }
    public sealed class BlendState
    {
        public static readonly BlendState AlphaBlend;
    }
    public sealed class SpriteFont
    {
        public Vector2 MeasureString(string text) { throw new NotSupportedException(); }
    }

    public class SpriteBatch
    {
        public SpriteBatch(GraphicsDevice device) {}
        public void Begin() {}
        public void Begin(SpriteSortMode order, BlendState blend) {}
        public void DrawString(SpriteFont font, string text, Vector2 position, Color color) {}
        public void Draw(Texture2D texture, Vector2 position, Color color) {}
        public void Draw(Texture2D texture, Vector2 position, Rectangle? source, Color color,
                         float rotation, Vector2 origin, float scale, SpriteEffects effects, float depth) {}
        public void Draw(Texture2D texture, Rectangle destination, Color color) {}
        public void End() {}
    }
}

namespace Microsoft.Xna.Framework.Audio
{
    public sealed class SoundEffect
    {
        public bool Play() { throw new NotSupportedException(); }
        public bool Play(float volume, float pitch, float pan) { throw new NotSupportedException(); }
    }
}

namespace Microsoft.Xna.Framework.Input
{
    public enum ButtonState { Released, Pressed }
    public static class GamePad
    {
        public static GamePadState GetState(PlayerIndex index) { throw new NotSupportedException(); }
    }
    public struct GamePadState
    {
        public GamePadButtons Buttons { get { throw new NotSupportedException(); } }
    }
    public struct GamePadButtons
    {
        public ButtonState Back { get { throw new NotSupportedException(); } }
    }
}

namespace Microsoft.Xna.Framework.Input.Touch
{
    public enum TouchLocationState { Invalid, Moved, Pressed, Released }
    [Flags]
    public enum GestureType { DoubleTap = 256, Hold = 16 }
    public struct GestureSample
    {
        public GestureType GestureType { get { throw new NotSupportedException(); } }
    }
    public static class TouchPanel
    {
        public static GestureType EnabledGestures { get; set; }
        public static bool IsGestureAvailable { get { throw new NotSupportedException(); } }
        public static GestureSample ReadGesture() { throw new NotSupportedException(); }
        public static TouchCollection GetState() { throw new NotSupportedException(); }
    }
    public struct TouchCollection
    {
        public struct Enumerator : IDisposable
        {
            public TouchLocation Current { get { throw new NotSupportedException(); } }
            public bool MoveNext() { throw new NotSupportedException(); }
            public void Dispose() {}
        }
        public Enumerator GetEnumerator() { throw new NotSupportedException(); }
        public int Count { get { throw new NotSupportedException(); } }
        public TouchLocation this[int index] { get { throw new NotSupportedException(); } }
    }
    public struct TouchLocation
    {
        public int Id { get { throw new NotSupportedException(); } }
        public Vector2 Position { get { throw new NotSupportedException(); } }
        public TouchLocationState State { get { throw new NotSupportedException(); } }
    }
}
