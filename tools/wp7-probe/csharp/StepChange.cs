// SPDX-License-Identifier: GPL-3.0-only
// Move one unit per millisecond. A press changes the update rate while in motion.
using System;
using Microsoft.Xna.Framework;
using Microsoft.Xna.Framework.Input.Touch;

namespace StepChange
{
    public sealed class Runner : Game
    {
        int distance;

        public Runner()
        {
            var display = new GraphicsDeviceManager(this);
            display.PreferredBackBufferWidth = 80;
            display.PreferredBackBufferHeight = 48;
            TargetElapsedTime = TimeSpan.FromTicks(200000);
        }

        protected override void Update(GameTime time)
        {
            var touches = TouchPanel.GetState();
            if (touches.Count != 0 && touches[0].State == TouchLocationState.Pressed)
                TargetElapsedTime = TimeSpan.FromTicks(TargetElapsedTime.Ticks == 200000 ? 500000 : 200000);
            distance += (int)time.ElapsedGameTime.TotalMilliseconds;
        }

        protected override void Draw(GameTime time)
        {
            GraphicsDevice.Clear(new Color(distance, (int)time.TotalGameTime.TotalMilliseconds,
                                           (int)time.ElapsedGameTime.TotalMilliseconds));
        }
    }
}
