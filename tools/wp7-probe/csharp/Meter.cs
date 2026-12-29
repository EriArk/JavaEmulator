// SPDX-License-Identifier: GPL-3.0-only
// Original fixed-step diagnostic. The three color channels report updates, accepted effects and the last result.
using System;
using System.IO.IsolatedStorage;
using Microsoft.Xna.Framework;
using Microsoft.Xna.Framework.Audio;
using Microsoft.Xna.Framework.Input.Touch;

namespace Meter
{
    public sealed class Beat : Game
    {
        SoundEffect tone;
        int count, accepted;
        bool played;

        public Beat()
        {
            var display = new GraphicsDeviceManager(this);
            display.PreferredBackBufferWidth = 80;
            display.PreferredBackBufferHeight = 48;
            TargetElapsedTime = TimeSpan.FromTicks(200000);
            Content.RootDirectory = "Content";
        }

        protected override void LoadContent()
        {
            tone = Content.Load<SoundEffect>("Tone");
            var settings = IsolatedStorageSettings.ApplicationSettings;
            if (settings.Contains("beat")) count = (int)settings["beat"];
        }

        protected override void Update(GameTime time)
        {
            var fingers = TouchPanel.GetState();
            if (fingers.Count != 0 && fingers[0].State == TouchLocationState.Pressed)
            {
                if (fingers[0].Position.X >= 40) Exit();
                else TargetElapsedTime = TimeSpan.FromTicks(TargetElapsedTime.Ticks == 200000 ? 500000 : 200000);
            }
            played = tone.Play();
            if (played) accepted++;
            IsolatedStorageSettings.ApplicationSettings["beat"] = ++count;
        }

        protected override void Draw(GameTime time)
        {
            GraphicsDevice.Clear(new Color(count, accepted, played ? 255 : 0));
        }
    }
}
