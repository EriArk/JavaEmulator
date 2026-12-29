// SPDX-License-Identifier: GPL-3.0-only
// Compile-time declarations only. Saves go through the portable player.
using System;

namespace System.IO.IsolatedStorage
{
    public sealed class IsolatedStorageSettings
    {
        public static IsolatedStorageSettings ApplicationSettings { get { throw new NotSupportedException(); } }
        public bool Contains(string key) { throw new NotSupportedException(); }
        public object this[string key]
        {
            get { throw new NotSupportedException(); }
            set { throw new NotSupportedException(); }
        }
        public void Save() { throw new NotSupportedException(); }
    }
}
