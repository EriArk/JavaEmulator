using System.Reflection;
using System.Resources;
using System.Text;
using Dorado.Platform;
using Dorado.Platform.Desktop.Software;
using Microsoft.Xna.Framework.Input;
using Microsoft.Xna.Framework;
using Microsoft.Xna.Framework.Content;
using Microsoft.Xna.Framework.Graphics;

var backend = new SoftwareGraphicsBackend(32, 32);
var device = new GraphicsDevice(backend);
var white = new Texture2D(device, 2, 2);
white.SetData(new[] { Color.White, Color.White, Color.White, Color.White });
var glyph = new Rectangle(0, 0, 2, 2);
var font = (SpriteFont)Activator.CreateInstance(typeof(SpriteFont), BindingFlags.Instance | BindingFlags.NonPublic,
    null, new object[] { white, new[] { glyph }, new[] { new Rectangle(1, 2, 2, 2) }, new[] { 'A' },
        8, 1f, new[] { new Vector3(-1, 4, 1) }, null }, null);
var text = new StringBuilder("AA\nA");
var size = font.MeasureString(text);
if (size.X != 10 || size.Y != 16) throw new Exception("Unexpected measured size");
var batch = new SpriteBatch(device);
batch.Begin();
batch.DrawString(font, text, Vector2.Zero, Color.White);
batch.End();
foreach (var (x,y) in new[] { (1,2), (6,2), (1,10) })
    if (backend.DisplayPixels[x + 32*y].R != 255) throw new Exception($"Glyph missing at {x},{y}");
if (backend.DisplayPixels[4 + 2*32].R != 0) throw new Exception("Missing space between glyphs");

using var xnb = new MemoryStream();
using var writer = new BinaryWriter(xnb, Encoding.UTF8, true);
writer.Write("XNBm"u8); writer.Write((byte)4); writer.Write((byte)0); writer.Write(0);
writer.Write((byte)1); writer.Write("Microsoft.Xna.Framework.Content.StringReader"); writer.Write(0);
writer.Write((byte)0); writer.Write((byte)1); writer.Write("hello");
xnb.Position = 6;
writer.Write((int)xnb.Length);
var dir = Directory.CreateTempSubdirectory();
try {
    using (var rw = new ResourceWriter(Path.Combine(dir.FullName, "Guest.resources")))
        rw.AddResource("label", xnb.ToArray());
    var resources = ResourceManager.CreateFileBasedResourceManager("Guest", dir.FullName, null);
    using var content = new ResourceContentManager(null, resources);
    var label = content.Load<string>("label");
    if (label != "hello" || !ReferenceEquals(label, content.Load<string>("label"))) throw new Exception("Resource cache");
    content.Unload();
    if (content.Load<string>("label") != label) throw new Exception("Resource reload");
    try { content.Load<string>("absent"); throw new Exception("Expected missing resource"); }
    catch (ContentLoadException) {}
    resources.ReleaseAllResources();
} finally { dir.Delete(true); }

var input = new TestInput();
PlatformHost.Input = input;
input.Contact = new TouchPoint(4, 10, 20, TouchState.Pressed, 1);
PlatformHost.OnFrame(0);
if (TouchPanel.GetState()[0].TryGetPreviousLocation(out _)) throw new Exception("Unexpected predecessor for press");
input.Contact = new TouchPoint(4, 20, 35, TouchState.Moved, 1);
PlatformHost.OnFrame(1);
for (int i = 0; i < 2; i++)
{
    var touch = TouchPanel.GetState()[0];
    if (!touch.TryGetPreviousLocation(out var previous) || previous.State != TouchLocationState.Pressed ||
        previous.Position.X != 10 || touch.Position.X != 20) throw new Exception("Unstable touch history");
}
if (input.Reads != 2) throw new Exception("Multiple samples for one frame");

// Exercise the browser-only adapter without starting a desktop OS thread.
var runtime = typeof(Dorado.Runtime.ZuneAppRunner).Assembly;
var adapter = runtime.GetType("Dorado.Runtime.BrowserJobs", true)!.GetMethod("Adapt",
    BindingFlags.Static | BindingFlags.NonPublic)!;
var bytes = File.ReadAllBytes(Assembly.GetExecutingAssembly().Location);
var adapted = (byte[])adapter.Invoke(null, new object[] { bytes })!;
using var adaptedModule = Mono.Cecil.ModuleDefinition.ReadModule(new MemoryStream(adapted));
var example = adaptedModule.Types.Single(t => t.Name == nameof(ThreadExamples));
bool Calls(string member, string method) => example.Methods.Single(m => m.Name == member).Body.Instructions
    .Any(i => i.Operand is Mono.Cecil.MethodReference r && r.Name == method);
if (!Calls(nameof(ThreadExamples.Detached), "QueueDetachedJob") ||
    Calls(nameof(ThreadExamples.Observed), "QueueDetachedJob") || !Calls(nameof(ThreadExamples.Observed), "Join"))
    throw new Exception("Unexpected detached job adaptation");
int completed = 0;
PlatformHost.QueueDetachedJob(() => { completed++; PlatformHost.QueueDetachedJob(() => completed++); });
PlatformHost.OnFrame(2);
if (completed != 1) throw new Exception("Job did not run on the next update");
PlatformHost.OnFrame(3);
if (completed != 2) throw new Exception("Nested job did not run on the following update");

static class ThreadExamples
{
    public static void Detached(ThreadStart callback) => new Thread(callback).Start();
    public static void Observed(ThreadStart callback)
    {
        var thread = new Thread(callback);
        thread.Start();
        thread.Join();
    }
}

sealed class TestInput : IInputSource
{
    public TouchPoint Contact;
    public int Reads;
    public InputSnapshot Snapshot(long frame)
    {
        Reads++;
        return new InputSnapshot { Touches = new[] { Contact } };
    }
}
