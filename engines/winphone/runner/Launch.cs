// SPDX-License-Identifier: GPL-3.0-only
using Android.App;
using Android.Content;
using Android.Content.PM;
using Android.OS;
using Log = Android.Util.Log;
using Android.Widget;
using System.IO.Compression;
using System.Runtime.InteropServices;
using System.Xml.Linq;
using Newtonsoft.Json;
using WPR;
using WPR.Common;
using GameInfo = WPR.Models.Application;

namespace AbyssME.WinPhone;

[Activity(Name = "io.github.eriark.abyssme.wp7.runtime.Open", Exported = false)]
public class Open : Activity
{
    protected override void OnCreate(Bundle? state)
    {
        base.OnCreate(state);
        string package = Intent!.GetStringExtra("packagePath")!;
        string data = Path.GetDirectoryName(package)!;
        string installed = Intent.GetStringExtra("installed")!;
        SetContentView(new ProgressBar(this));
        _ = Task.Run(() =>
        {
            try
            {
                using var stream = File.OpenRead(package);
                var game = Import(stream, data);
                RunOnUiThread(() => {
                    var launch = new Intent();
                    launch.SetClassName(PackageName!, "io.github.eriark.abyssme.wp7.runtime.Player");
                    launch.PutExtra("storage", data);
                    launch.PutExtra("installed", installed);
                    launch.PutExtra("game", JsonConvert.SerializeObject(game));
                    StartActivity(launch);
                    Finish();
                });
            }
            catch (Exception ex)
            {
                Log.Error("AbyssXNA", ex.ToString());
                RunOnUiThread(() => SetContentView(new TextView(this) { Text = ex.GetBaseException().Message }));
            }
        });
    }

    private static GameInfo Import(Stream package, string storage)
    {
        using var archive = new ZipArchive(package, ZipArchiveMode.Read);
        XElement Manifest(string name)
        {
            using var file = (archive.GetEntry(name) ?? throw new InvalidDataException(name)).Open();
            return XDocument.Load(file).Root!;
        }
        var app = Manifest("WMAppManifest.xml").Elements().Single(e => e.Name.LocalName == "App");
        if ((string?)app.Attribute("RuntimeType") != "XNA") throw new InvalidDataException("An XNA XAP is required.");
        var id = Guid.Parse((string)app.Attribute("ProductID")!).ToString("D");
        var manifest = Manifest("AppManifest.xaml");
        var game = new GameInfo {
            Name = (string)app.Attribute("Title")!, ProductId = id,
            EntryPoint = (string)manifest.Attribute("EntryPointType")!,
            Assembly = (string)manifest.Attribute("EntryPointAssembly")! + ".dll",
            Author = (string?)app.Attribute("Author") ?? "", Publisher = (string?)app.Attribute("Publisher") ?? "",
            ApplicationType = WPR.Models.ApplicationType.XNA
        };
        if (Path.GetFileName(game.Assembly) != game.Assembly) throw new InvalidDataException("Invalid entry assembly");
        var target = Path.Combine(storage, GameInfo.DataStoreFolder, id);
        if (!Directory.Exists(target))
        {
            var staging = target + "." + Guid.NewGuid().ToString("N");
            Directory.CreateDirectory(staging);
            try
            {
                foreach (var entry in archive.Entries)
                {
                    var name = entry.FullName.Replace('\\', '/');
                    var file = Path.GetFullPath(Path.Combine(staging, name));
                    if (!file.StartsWith(staging + "/", StringComparison.Ordinal)) throw new InvalidDataException(name);
                    if (name.EndsWith('/')) continue;
                    Directory.CreateDirectory(Path.GetDirectoryName(file)!);
                    entry.ExtractToFile(file);
                }
                if (!File.Exists(Path.Combine(staging, game.Assembly))) throw new InvalidDataException(game.Assembly);
                var references = Directory.CreateTempSubdirectory("xna-ref-");
                try
                {
                    foreach (var name in new[] { "FNA.dll", "mscorlib.dll", "System.Runtime.dll" })
                    {
                        using var input = typeof(Open).Assembly.GetManifestResourceStream("AbyssME.WinPhone." + name)
                            ?? throw new InvalidDataException("Missing reference assembly " + name);
                        using var output = File.Create(Path.Combine(references.FullName, name));
                        input.CopyTo(output);
                    }
                    new ApplicationPatcher(references.FullName).Patch(staging, _ => { }, CancellationToken.None);
                }
                finally { references.Delete(true); }
                Directory.Move(staging, target);
            }
            finally { if (Directory.Exists(staging)) Directory.Delete(staging, true); }
        }
        game.PatchedVersion = ApplicationPatcher.Version;
        return game;
    }
}

[Activity(Name = "io.github.eriark.abyssme.wp7.runtime.Player", Exported = false, Process = ":xna",
    ScreenOrientation = ScreenOrientation.Landscape,
    Theme = "@android:style/Theme.Material.NoActionBar.Fullscreen",
    ConfigurationChanges = ConfigChanges.Orientation | ConfigChanges.ScreenSize | ConfigChanges.KeyboardHidden)]
public class Player : Org.Libsdl.App.SDLActivity
{
    [DllImport("main")] private static extern void SetMain(Action action);
    private static readonly Action RunGame = Run;
    private static GameInfo? game;
    private static Player? active;
    protected override void OnCreate(Bundle? state)
    {
        active = this;
        Configuration.Current = new Configuration(Intent!.GetStringExtra("storage") ?? FilesDir!.AbsolutePath);
        game = JsonConvert.DeserializeObject<GameInfo>(Intent!.GetStringExtra("game")!);
        Microsoft.Xna.Framework.Graphics.GraphicsDevice.FramePresented = OnFrame;
        Microsoft.Xna.Framework.Game.RuntimeError = ReportError;
        base.OnCreate(state);
    }
    private static long frames;
    private static readonly System.Diagnostics.Stopwatch Clock = System.Diagnostics.Stopwatch.StartNew();
    private static readonly HashSet<string> Errors = new();

    private static void OnFrame()
    {
        frames++;
        if (Clock.ElapsedMilliseconds < 250) return;
        Java.Lang.JavaSystem.SetProperty("abyssme.wp7.frames", frames.ToString(System.Globalization.CultureInfo.InvariantCulture));
        Clock.Restart();
    }
    private static void ReportError(Exception error)
    {
        lock (Errors)
        {
            if (Errors.Count < 16 && Errors.Add(error.GetType().Name + error.Message))
                Log.Error("AbyssXNA", error.ToString());
        }
    }
    protected override string? MainSharedObject
    {
        get
        {
            var directory = Java.Lang.JavaSystem.GetProperty("abyssme.wp7.nativeDir");
            return directory == null ? base.MainSharedObject : Path.Combine(directory, "libmain.so");
        }
    }
    public override void LoadLibraries()
    {
        base.LoadLibraries();
        SetMain(RunGame);
    }
    private static void Run()
    {
        try { ApplicationLaunch.Start(game!, null).GetAwaiter().GetResult(); }
        catch (Exception ex)
        {
            Log.Error("AbyssXNA", ex.ToString());
            active?.RunOnUiThread(() => Toast.MakeText(active, ex.GetBaseException().Message, ToastLength.Long)?.Show());
        }
    }
}
