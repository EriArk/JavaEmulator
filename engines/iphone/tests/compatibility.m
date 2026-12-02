// Build against the pinned touchHLE test headers and common-3.0.sdk.
#include "system_headers.h"
#include <dlfcn.h>
#include <errno.h>
#include <sys/mount.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define CHECK(expr) do { if (!(expr)) { NSLog(@"FAIL line %d", __LINE__); exit(1); } } while (0)

@interface CLLocationManager : NSObject
+ (BOOL)locationServicesEnabled;
- (BOOL)locationServicesEnabled;
@end
@interface NSString (Compatibility)
- (const char *)UTF8String;
- (id)initWithCharactersNoCopy:(uint16_t *)text length:(NSUInteger)len freeWhenDone:(BOOL)own;
- (NSUInteger)length;
- (uint16_t)characterAtIndex:(NSUInteger)index;
@end
@interface NSObject (Implementation)
- (void *)methodForSelector:(SEL)selector;
@end
@interface Probe : NSObject
- (int)increment:(int)value;
@end
@implementation Probe
- (int)increment:(int)value { return value + 1; }
@end
@interface Child : Probe
@end
@implementation Child
@end
@interface UIApplication (Bar)
- (CGRect)statusBarFrame;
- (void)setStatusBarHidden:(BOOL)hidden;
- (void)setStatusBarOrientation:(NSInteger)orientation;
@end
@interface UIImageView (Frames)
- (void)setAnimationImages:(NSArray *)images;
- (void)setAnimationDuration:(double)duration;
- (void)setAnimationRepeatCount:(NSInteger)count;
- (NSInteger)animationRepeatCount;
- (void)startAnimating;
- (void)stopAnimating;
- (BOOL)isAnimating;
@end
@interface UIImage (Resource)
+ (UIImage *)imageNamed:(NSString *)name;
- (CGImageRef)CGImage;
@end
@interface CALayer (FrameContents)
- (id)contents;
@end
@interface NSDate : NSObject
+ (id)dateWithTimeIntervalSinceNow:(double)seconds;
@end
@interface NSRunLoop : NSObject
+ (id)currentRunLoop;
- (void)runUntilDate:(NSDate *)date;
@end
@interface NSBundle : NSObject
+ (id)mainBundle;
- (NSString *)bundlePath;
- (NSString *)pathForResource:(NSString *)name ofType:(NSString *)ext;
@end
@interface NSDictionary (OrderedValues)
- (NSArray *)objectsForKeys:(NSArray *)keys notFoundMarker:(id)marker;
@end
@interface NSFileManager : NSObject
+ (id)defaultManager;
- (NSDictionary *)attributesOfItemAtPath:(NSString *)path error:(id *)error;
@end
@interface NSURL (Path)
+ (id)fileURLWithPath:(NSString *)path;
@end

typedef struct Block {
    void *isa;
    int flags, reserved;
    void (*invoke)(struct Block *);
    void *descriptor;
    int captured;
} Block;
static int calls, initialized, token, lock;
static void (*once)(int *, Block *);
static void (*lockSpin)(int *), (*unlockSpin)(int *);
static bool (*trySpin)(int *);
static void initialize(Block *block) {
    ++calls;
    usleep(20000);
    initialized = block->captured;
}
static void *threadMain(void *arg) {
    once(&token, arg);
    CHECK(initialized == 73);
    lockSpin(&lock);
    CHECK(!trySpin(&lock));
    unlockSpin(&lock);
    return NULL;
}
static void arm11Load(void) {
    unsigned word = 0x12345678;
    register uintptr_t address __asm__("r3") = (uintptr_t)&word;
    // LDR r3, [r3], #0. Some early ARM binaries use this encoding for *p.
    __asm__ volatile(".long 0xe4933000" : "+r"(address) : : "memory");
    CHECK(address == word);
}

static void synchronization(void) {
    once = dlsym(RTLD_DEFAULT, "dispatch_once");
    lockSpin = dlsym(RTLD_DEFAULT, "OSSpinLockLock");
    unlockSpin = dlsym(RTLD_DEFAULT, "OSSpinLockUnlock");
    trySpin = dlsym(RTLD_DEFAULT, "OSSpinLockTry");
    Block block = {.invoke = initialize, .captured = 73};
    pthread_t worker;
    CHECK(trySpin(&lock));
    CHECK(!pthread_create(&worker, NULL, threadMain, &block));
    usleep(5000);
    once(&token, &block);
    usleep(5000);
    unlockSpin(&lock);
    CHECK(!pthread_join(worker, NULL));
    CHECK(calls == 1 && token == -1);
    pthread_cond_t condition = PTHREAD_COND_INITIALIZER;
    pthread_mutex_t mutex = PTHREAD_MUTEX_INITIALIZER;
    __typeof__(&pthread_cond_timedwait_relative_np) waitRelative = dlsym(RTLD_DEFAULT, "pthread_cond_timedwait_relative_np");
    CHECK(waitRelative != NULL);
    struct timespec interval = {0, 1000000};
    CHECK(!pthread_mutex_lock(&mutex));
    CHECK(waitRelative(&condition, &mutex, &interval) == ETIMEDOUT);
    CHECK(!pthread_mutex_unlock(&mutex));
    CHECK(!pthread_cond_destroy(&condition));
    CHECK(!pthread_mutex_destroy(&mutex));
    Probe *obj = [Child new];
    int (*imp)(id, SEL, int) = [obj methodForSelector:@selector(increment:)];
    CHECK(imp(obj, @selector(increment:), 8) == 9);
    NSString *str = @"abc";
    NSUInteger (*length)(id, SEL) = [str methodForSelector:@selector(length)];
    CHECK(length(str, @selector(length)) == 3);
    [obj release];
}
static void strings(void) {
    const uint16_t original[] = {0xfeff, 0, 0xd83d, 0xde80};
    for (int own = 0; own <= 1; ++own) {
        uint16_t *p = malloc(sizeof(original));
        memcpy(p, original, sizeof(original));
        NSString *s = [[NSString alloc] initWithCharactersNoCopy:p length:4 freeWhenDone:own];
        CHECK([s length] == 4);
        for (unsigned i = 0; i < 4; ++i) CHECK([s characterAtIndex:i] == original[i]);
        [s release];
        if (!own) free(p);
    }
    NSString *empty = [[NSString alloc] initWithCharactersNoCopy:NULL length:0 freeWhenDone:YES];
    CHECK(empty && [empty length] == 0);
    [empty release];
}
typedef struct {
    unsigned version;
    const void *(*pointer)(void *);
    void (*releasePointer)(void *, const void *);
    size_t (*readAt)(void *, void *, int64_t, size_t);
    void (*releaseInfo)(void *);
} Direct;
static char bytes[] = "abcde";
static int released, unpinned, pins;
static const void *pointer(void *info) { ++pins; return info; }
static void unpin(void *info, const void *p) { CHECK(p == info); ++unpinned; }
static void releaseInfo(void *info) { CHECK(info == bytes); ++released; }
static size_t readAt(void *info, void *out, int64_t pos, size_t count) {
    CHECK(pos >= 0 && pos < 5 && count <= 5 - pos);
    memcpy(out, (char *)info + pos, 1);
    return 1;
}
static void providers(void) {
    CGDataProviderRef (*create)(void *, int64_t, Direct *) = dlsym(RTLD_DEFAULT, "CGDataProviderCreateDirect");
    void (*dispose)(CGDataProviderRef) = dlsym(RTLD_DEFAULT, "CGDataProviderRelease");
    Direct callbacks = {1, pointer, unpin, readAt, releaseInfo};
    CHECK(!create(bytes, 5, &callbacks));
    callbacks.version = 0;
    for (int i = 0; i < 2; ++i) {
        CGDataProviderRef provider = create(bytes, 5, &callbacks);
        CHECK(provider && released == i && pins == i);
        CFDataRef data = CGDataProviderCopyData(provider);
        CHECK(CFDataGetLength(data) == 5 && !memcmp(bytes, CFDataGetBytePtr(data), 5));
        CFRelease(data);
        dispose(provider);
        CHECK(released == i + 1 && unpinned == 1);
        callbacks.pointer = NULL;
    }
    CGDataProviderRef empty = create(bytes, 0, &callbacks);
    CFDataRef data = CGDataProviderCopyData(empty);
    CHECK(data && CFDataGetLength(data) == 0);
    CFRelease(data);
    dispose(empty);
}
typedef struct { unsigned n, channels, size; void *data; } BufferList;
static void audio(void) {
    int (*openFile)(id, char, unsigned, void **) = dlsym(RTLD_DEFAULT, "AudioFileOpenURL");
    int (*wrap)(void *, bool, void **) = dlsym(RTLD_DEFAULT, "ExtAudioFileWrapAudioFileID");
    int (*readAudio)(void *, unsigned *, BufferList *) = dlsym(RTLD_DEFAULT, "ExtAudioFileRead");
    int (*dispose)(void *) = dlsym(RTLD_DEFAULT, "ExtAudioFileDispose");
    int (*closeFile)(void *) = dlsym(RTLD_DEFAULT, "AudioFileClose");
    NSString *path = [[NSBundle mainBundle] pathForResource:@"sample" ofType:@"wav"];
    void *file = NULL, *wrapper = NULL;
    CHECK(openFile([NSURL fileURLWithPath:path], 1, 0, &file) == 0);
    CHECK(wrap(file, true, &wrapper) != 0 && !wrapper);
    CHECK(wrap(file, false, &wrapper) == 0);
    int (*property)(void *, unsigned, unsigned *, void *) = dlsym(RTLD_DEFAULT, "ExtAudioFileGetProperty");
    unsigned size = 40;
    unsigned char format[40];
    CHECK(!property(wrapper, 'cfmt', &size, format) && size == 40);
    unsigned frames = 8;
    int16_t samples[8] = {0};
    BufferList buffer = {1, 1, sizeof(samples), samples};
    CHECK(readAudio(wrapper, &frames, &buffer) == 0);
    CHECK(frames == 3 && buffer.size == 6 && samples[2] == 1234);
    frames = 1;
    CHECK(!readAudio(wrapper, &frames, &buffer) && frames == 0 && buffer.size == 0);
    CHECK(dispose(wrapper) == 0 && closeFile(file) == 0);
}
static unsigned ready, received;
static int streamContext;
static const unsigned char wave[] = {
    'R','I','F','F',40,0,0,0,'W','A','V','E',
    'f','m','t',' ',16,0,0,0,1,0,1,0, 0x22,0x56,0,0,
    0x44,0xac,0,0,2,0,16,0, 'd','a','t','a',4,0,0,0, 7,0,9,0
};
static void streamProperty(void *ctx, void *stream, unsigned key, unsigned *flags) {
    CHECK(ctx == &streamContext && flags && stream);
    if (key == 'redy') ++ready;
}
static void streamData(void *ctx, unsigned len, unsigned frames, const void *bytes, const void *desc) {
    CHECK(ctx == &streamContext && !desc && ready == 1 && len == frames * 2);
    CHECK(received + len <= 4 && !memcmp(bytes, wave + 44 + received, len));
    received += len;
}
static void waveStream(void) {
    int (*open)(void *, __typeof__(&streamProperty), __typeof__(&streamData), unsigned, void **) =
        dlsym(RTLD_DEFAULT, "AudioFileStreamOpen");
    int (*parse)(void *, unsigned, const void *, unsigned) = dlsym(RTLD_DEFAULT, "AudioFileStreamParseBytes");
    int (*close)(void *) = dlsym(RTLD_DEFAULT, "AudioFileStreamClose");
    void *stream = NULL;
    CHECK(!open(&streamContext, streamProperty, streamData, 'WAVE', &stream));
    for (unsigned i = 0; i < sizeof(wave); ++i) CHECK(!parse(stream, 1, wave + i, 0));
    CHECK(received == 4 && ready == 1 && !close(stream));
}
static void ui(void) {
    UIApplication *app = [UIApplication new];
    [app setStatusBarHidden:NO];
    CGRect bar = [app statusBarFrame];
    CHECK(bar.size.width == 320 && bar.size.height == 20 && bar.origin.y == 0);
    [app setStatusBarOrientation:3];
    bar = [app statusBarFrame];
    CHECK(bar.size.width == 20 && bar.size.height == 480);
    CGRect available = [[UIScreen mainScreen] applicationFrame];
    CHECK(available.size.width == 300 && available.size.height == 480);
    [app setStatusBarHidden:YES];
    bar = [app statusBarFrame];
    CHECK(bar.size.width == 0 && bar.size.height == 0);
    [app setStatusBarOrientation:1];
    UIImageView *view = [[UIImageView alloc] initWithFrame:CGRectMake(0, 0, 8, 8)];
    UIImage *a = [UIImage imageNamed:@"frame.png"];
    UIImage *b = [UIImage imageNamed:@"other.png"];
    CHECK(a && b && [a CGImage] != [b CGImage]);
    [view setAnimationImages:[NSArray arrayWithObjects:a, b, nil]];
    [view setAnimationDuration:0.4];
    [view setAnimationRepeatCount:2];
    CHECK([view animationRepeatCount] == 2);
    [view startAnimating];
    CHECK([view isAnimating]);
    CHECK([[view layer] contents] == (id)[a CGImage]);
    [[NSRunLoop currentRunLoop] runUntilDate:[NSDate dateWithTimeIntervalSinceNow:0.28]];
    CHECK([[view layer] contents] == (id)[b CGImage]);
    [[NSRunLoop currentRunLoop] runUntilDate:[NSDate dateWithTimeIntervalSinceNow:0.7]];
    CHECK(![view isAnimating]);
    [view setAnimationRepeatCount:0];
    [view startAnimating];
    [[NSRunLoop currentRunLoop] runUntilDate:[NSDate dateWithTimeIntervalSinceNow:0.2]];
    CHECK([view isAnimating]);
    [view stopAnimating];
    CHECK(![view isAnimating]);
    [view release];
}
static const uint32_t sectionWord __attribute__((used, section("__DATA,__abysscheck"))) = 0xabc01234;

int main(void) {
    NSAutoreleasePool *pool = [NSAutoreleasePool new];
    CLLocationManager *manager = [CLLocationManager new];
    CHECK(![CLLocationManager locationServicesEnabled] && ![manager locationServicesEnabled]);
    [manager release];
    NSLog(@"PASS location");
    strings(); NSLog(@"PASS strings");
    providers(); NSLog(@"PASS provider");
    NSFileManager *files = [NSFileManager defaultManager];
    NSDictionary *attributes = [files attributesOfItemAtPath:[[NSBundle mainBundle] bundlePath] error:NULL];
    CHECK([(NSString *)[attributes objectForKey:@"NSFileType"] isEqualToString:@"NSFileTypeDirectory"]);
    NSArray *keys = [NSArray arrayWithObjects:@"missing", @"NSFileType", nil];
    NSArray *values = [attributes objectsForKeys:keys notFoundMarker:@"absent"];
    NSArray *expected = [NSArray arrayWithObjects:@"absent", @"NSFileTypeDirectory", nil];
    CHECK([values isEqualToArray:expected]);
    __typeof__(&getfsstat) mounts = dlsym(RTLD_DEFAULT, "getfsstat");
    CHECK(mounts != NULL);
    struct statfs volume;
    CHECK(mounts(NULL, 0, MNT_NOWAIT) == 1);
    CHECK(mounts(&volume, 1, MNT_NOWAIT) == 0);
    CHECK(mounts(&volume, sizeof(volume), MNT_NOWAIT) == 1);
    CHECK(strcmp(volume.f_mntonname, "/") == 0);
    const uint32_t *(*sectionData)(const char *, const char *, uint32_t *) = dlsym(RTLD_DEFAULT, "getsectdata");
    uint32_t sectionSize = 0;
    CHECK(sectionData && sectionData("__DATA", "__abysscheck", &sectionSize) == &sectionWord);
    CHECK(sectionSize == sizeof(sectionWord));
    CHECK(!sectionData("__TEXT", "__abysscheck", &sectionSize) && sectionSize == 0);
    extern NSString *NSTemporaryDirectory(void);
    char path[1024];
    snprintf(path, sizeof(path), "%s/byte-check", [NSTemporaryDirectory() UTF8String]);
    FILE *output = fopen(path, "wb");
    CHECK(output && fputc(-6, output) == 250 && fclose(output) == 0);
    FILE *input = fopen(path, "rb");
    CHECK(input && fgetc(input) == 250 && fclose(input) == 0);
    arm11Load();
    synchronization(); NSLog(@"PASS synchronization and IMP");
    audio(); waveStream(); NSLog(@"PASS audio");
    ui(); NSLog(@"PASS UIKit");
    [pool drain];
    NSLog(@"ABYSS COMPATIBILITY PASS");
    return 0;
}
