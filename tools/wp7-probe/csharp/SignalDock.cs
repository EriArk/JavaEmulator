// SPDX-License-Identifier: GPL-3.0-only
// An original touch game. Catch six signals and light the harbor.
using System;
using System.IO.IsolatedStorage;
using Microsoft.Xna.Framework;
using Microsoft.Xna.Framework.Audio;
using Microsoft.Xna.Framework.Graphics;
using Microsoft.Xna.Framework.Input;
using Microsoft.Xna.Framework.Input.Touch;

namespace SignalDock
{
    public sealed class Harbor : Game
    {
        readonly GraphicsDeviceManager graphics;
        readonly int[] lanes = { 400, 160, 640, 280, 520, 400 };
        SpriteBatch sprites;
        Texture2D pixel, title, win;
        SoundEffect chime;
        Vector2 signal;
        Rectangle boat;
        int score, x = 200, flash;
        const string Progress = "caught";

        public Harbor()
        {
            graphics = new GraphicsDeviceManager(this);
            graphics.PreferredBackBufferWidth = 800;
            graphics.PreferredBackBufferHeight = 480;
            graphics.IsFullScreen = true;
            Content.RootDirectory = "Content";
            TargetElapsedTime = TimeSpan.FromTicks(333333);
        }

        protected override void Initialize()
        {
            var settings = IsolatedStorageSettings.ApplicationSettings;
            if (settings.Contains(Progress))
                score = (int)settings[Progress];
            if (score < 0 || score > lanes.Length)
                score = 0;
            Launch();
            base.Initialize();
        }

        protected override void LoadContent()
        {
            sprites = new SpriteBatch(GraphicsDevice);
            pixel = new Texture2D(GraphicsDevice, 1, 1);
            pixel.SetData(new[] { Color.White });
            title = Content.Load<Texture2D>("Title");
            win = Content.Load<Texture2D>("Win");
            chime = Content.Load<SoundEffect>("Chime");
        }

        void Launch()
        {
            if (score < lanes.Length)
                signal = new Vector2(lanes[score], 96);
        }

        void Remember()
        {
            var settings = IsolatedStorageSettings.ApplicationSettings;
            settings[Progress] = score;
            settings.Save();
        }

        protected override void Update(GameTime time)
        {
            if (GamePad.GetState(PlayerIndex.One).Buttons.Back == ButtonState.Pressed)
                Exit();
            var contacts = TouchPanel.GetState();
            int held = 0;
            for (int i = 0; i < contacts.Count; i++)
            {
                var touch = contacts[i];
                if (touch.State == TouchLocationState.Released)
                    continue;
                if (score == lanes.Length && touch.State == TouchLocationState.Pressed)
                {
                    score = 0;
                    Remember();
                    Launch();
                }
                if (held == 0)
                    x = (int)MathHelper.Clamp(touch.Position.X, 50, 750);
                held++;
            }
            int reach = held >= 2 ? 106 : 48;
            boat = new Rectangle(x - reach, 390, 2 * reach, 14);
            if (flash > 0) flash--;
            if (score < lanes.Length)
            {
                signal.Y += 300f * (float)time.ElapsedGameTime.TotalSeconds;
                var bounds = new Rectangle((int)signal.X - 8, (int)signal.Y - 8, 16, 16);
                if (boat.Intersects(bounds))
                {
                    score++;
                    Remember();
                    chime.Play(0.5f, score == lanes.Length ? 1f : 0f, 0f);
                    Launch();
                }
                else if (signal.Y > 472)
                {
                    flash = 8;
                    Launch();
                }
            }
            base.Update(time);
        }

        void Block(int left, int top, int width, int height, Color color)
        {
            sprites.Draw(pixel, new Rectangle(left, top, width, height), color);
        }

        protected override void Draw(GameTime time)
        {
            var sea = new Color(19, 61, 89);
            var light = new Color(255, 213, 96);
            var hull = new Color(106, 235, 216);
            GraphicsDevice.Clear(new Color(8, 23, 48));
            sprites.Begin();
            sprites.Draw(title, new Rectangle(0, 0, 800, 80), Color.White);
            for (int i = 0; i < lanes.Length; i++)
                Block(474 + 38 * i, 32, 28, 16, i < score ? light : sea);
            for (int i = 0; i < 12; i++)
            {
                Block(48 + (i * 257) % 708, 126 + (i * 79) % 216, 5, 5, sea);
                Block(i * 70 - 14, 452 - (i % 3) * 6, 46, 4, sea);
            }
            Block(0, 425, 800, 4, flash > 0 ? new Color(253, 95, 81) : sea);
            sprites.Draw(pixel, boat, hull);
            Block(x - 35, 404, 70, 8, sea);
            Block(x - 10, 378, 20, 12, Color.White);
            if (score == lanes.Length)
                sprites.Draw(win, new Rectangle(100, 160, 600, 140), Color.White);
            else
            {
                int sx = (int)signal.X, sy = (int)signal.Y;
                Block(sx - 3, sy - 42, 6, 18, sea);
                Block(sx - 12, sy - 6, 24, 12, light);
                Block(sx - 6, sy - 12, 12, 24, light);
                Block(sx - 4, sy - 4, 8, 8, Color.White);
            }
            sprites.End();
            base.Draw(time);
        }
    }
}
