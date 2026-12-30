// SPDX-License-Identifier: GPL-3.0-only
using System;
using Microsoft.Xna.Framework;
using Microsoft.Xna.Framework.Input.Touch;

namespace Finally
{
    // The framebuffer records the order of effects even if Update throws before presentation.
    public sealed class Control : Game
    {
        private int trace;

        private void Mark(int digit)
        {
            trace = trace * 10 + digit;
            GraphicsDevice.Clear(new Color((trace >> 16) & 255, (trace >> 8) & 255, trace & 255));
        }

        private int ReturnEarly()
        {
            try
            {
                Mark(1);
                try { Mark(2); return 7; }
                finally { Mark(3); }
            }
            finally
            {
                try { Mark(4); }
                finally { Mark(5); }
            }
        }

        private void Fault(int mode)
        {
            try
            {
                Mark(1);
                if (mode == 2) Mark(10 / (mode - 2));
                if (mode == 8) Mark((new int[1])[mode]);
                if (mode == 9) Mark(new int[mode - 10].Length);
                throw null;
            }
            finally
            {
                Mark(2);
                if (mode == 3) throw new Exception();
            }
        }

        private void Recurse() { Recurse(); }

        protected override void Update(GameTime time)
        {
            TouchCollection contacts = TouchPanel.GetState();
            int mode = (int)contacts[0].Position.X;
            if (mode == 0) Mark(ReturnEarly());
            else if (mode == 1)
            {
                for (int i = 0; i < 3; i++)
                {
                    try
                    {
                        if (i == 0) continue;
                        Mark(3);
                        break;
                    }
                    finally { Mark(i + 1); }
                }
                Mark(4);
            }
            else if (mode == 4)
            {
                try { Mark(1); }
                finally { while (true) {} }
            }
            else if (mode == 5)
            {
                TouchCollection.Enumerator a = contacts.GetEnumerator();
                if (a.MoveNext())
                {
                    TouchCollection.Enumerator b = a;
                    if (a.MoveNext()) Mark((int)a.Current.Position.Y);
                    Mark((int)b.Current.Position.Y);
                }
                foreach (TouchLocation p in contacts)
                {
                    if (p.Position.Y == 2) break;
                    Mark((int)p.Position.Y);
                }
                Mark(4);
            }
            else if (mode == 7)
            {
                try { Recurse(); }
                finally { Mark(9); }
            }
            else
            {
                try { Fault(mode); }
                finally
                {
                    try { Mark(3); }
                    finally { Mark(4); }
                    Mark(5);
                }
                Mark(9);
            }
        }

        protected override void Draw(GameTime time) {}
    }
}
