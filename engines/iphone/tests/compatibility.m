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
- (NSInteger)compare:(NSString *)other options:(NSUInteger)options;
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
@interface NSScanner : NSObject
+ (instancetype)scannerWithString:(NSString *)string;
- (NSUInteger)scanLocation;
- (BOOL)scanHexInt:(unsigned *)result;
@end
@interface NSNumber (OrientationValue)
- (int)intValue;
@end
@interface UIApplication (Bar)
- (NSInteger)statusBarOrientation;
- (CGRect)statusBarFrame;
- (void)setStatusBarHidden:(BOOL)hidden;
- (void)setStatusBarOrientation:(NSInteger)orientation;
@end
@interface UIViewController : NSObject
- (NSInteger)interfaceOrientation;
@end
@interface UIView (Autoresizing)
- (void)setAutoresizingMask:(NSUInteger)mask;
- (void)setAutoresizesSubviews:(BOOL)enabled;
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
- (void)drawAtPoint:(CGPoint)point;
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
static void bitmapAndLocale(void) {
    void *(*deviceRGB)(void) = dlsym(RTLD_DEFAULT, "CGColorSpaceCreateDeviceRGB");
    CGContextRef (*context)(void *, size_t, size_t, size_t, size_t, void *, unsigned) =
        dlsym(RTLD_DEFAULT, "CGBitmapContextCreate");
    CGImageRef (*snapshot)(CGContextRef) = dlsym(RTLD_DEFAULT, "CGBitmapContextCreateImage");
    CGDataProviderRef (*provider)(CGImageRef) = dlsym(RTLD_DEFAULT, "CGImageGetDataProvider");
    void (*releaseImage)(CGImageRef) = dlsym(RTLD_DEFAULT, "CGImageRelease");
    void (*releaseContext)(CGContextRef) = dlsym(RTLD_DEFAULT, "CGContextRelease");
    void (*releaseColor)(void *) = dlsym(RTLD_DEFAULT, "CGColorSpaceRelease");
    unsigned char bgra[] = {1,2,3,128,7,7,7,7,4,5,6,255,7,7,7,7};
    unsigned char rgba[] = {3,2,1,128,6,5,4,255};
    void *rgb = deviceRGB();
    CGContextRef c = context(bgra, 1, 2, 8, 8, rgb, 0x2002);
    CHECK(c);
    CGImageRef image = snapshot(c);
    CHECK(image);
    bgra[2] = 0;
    CFDataRef bytes = CGDataProviderCopyData(provider(image));
    CHECK(CFDataGetLength(bytes) == sizeof(rgba) && !memcmp(CFDataGetBytePtr(bytes), rgba, sizeof(rgba)));
    CFRelease(bytes); releaseImage(image); releaseContext(c);
    unsigned char row[12] = {0};
    c = context(row, 3, 1, 8, sizeof(row), rgb, 0x2002);
    CHECK(c);
    void (*save)(CGContextRef) = dlsym(RTLD_DEFAULT, "CGContextSaveGState");
    void (*restore)(CGContextRef) = dlsym(RTLD_DEFAULT, "CGContextRestoreGState");
    void (*translate)(CGContextRef, float, float) = dlsym(RTLD_DEFAULT, "CGContextTranslateCTM");
    void (*clip)(CGContextRef, CGRect) = dlsym(RTLD_DEFAULT, "CGContextClipToRect");
    void (*fill)(CGContextRef, CGRect) = dlsym(RTLD_DEFAULT, "CGContextFillRect");
    void (*color)(CGContextRef, float, float, float, float) = dlsym(RTLD_DEFAULT, "CGContextSetRGBFillColor");
    CGRect pixel = {{0, 0}, {1, 1}}, all = {{0, 0}, {3, 1}};
    save(c);
    translate(c, 1, 0);
    clip(c, pixel);
    translate(c, -1, 0);
    color(c, 1, 0, 0, 1);
    fill(c, all);
    CHECK(row[3] == 0 && row[6] == 255 && row[7] == 255 && row[11] == 0);
    restore(c);
    color(c, 0, 1, 0, 1);
    fill(c, all);
    CHECK(row[1] == 255 && row[5] == 255 && row[9] == 255);
    releaseContext(c); releaseColor(rgb);
    id (*canonical)(void *, id) = dlsym(RTLD_DEFAULT, "CFLocaleCreateCanonicalLocaleIdentifierFromString");
    id locale = canonical(NULL, @"EN-us");
    CHECK([locale isEqualToString:@"en_US"]);
    [locale release];
}

// Guest layouts from CoreAudioTypes.h and AudioQueue.h for the ARM32 ABI.
typedef struct {
    double sampleRate;
    uint32_t id, flags, bytesPerPacket, framesPerPacket, bytesPerFrame, channels, bits, reserved;
} QueueFormat;
typedef struct { uint32_t capacity; void *data; uint32_t used; } QueueBuffer;
typedef struct { double sample; unsigned char other[48]; uint32_t flags, reserved; } QueueTime;
static void queueCallback(void *context, void *queue, QueueBuffer *buffer) {}

static void queueTimes(void) {
    int (*create)(const QueueFormat *, __typeof__(&queueCallback), void *, void *, void *, unsigned, void **) =
        dlsym(RTLD_DEFAULT, "AudioQueueNewOutput");
    int (*allocate)(void *, unsigned, QueueBuffer **) = dlsym(RTLD_DEFAULT, "AudioQueueAllocateBuffer");
    int (*append)(void *, QueueBuffer *, unsigned, void *) = dlsym(RTLD_DEFAULT, "AudioQueueEnqueueBuffer");
    int (*timed)(void *, QueueBuffer *, unsigned, void *, unsigned, unsigned, unsigned, void *, void *, QueueTime *) =
        dlsym(RTLD_DEFAULT, "AudioQueueEnqueueBufferWithParameters");
    int (*reset)(void *) = dlsym(RTLD_DEFAULT, "AudioQueueReset");
    int (*dispose)(void *, bool) = dlsym(RTLD_DEFAULT, "AudioQueueDispose");
    QueueFormat format = {22050, 'lpcm', 12, 4, 1, 4, 2, 16, 0};
    QueueBuffer *a, *b;
    void *queue;
    QueueTime time;
    CHECK(create && allocate && append && timed && reset && dispose);
    CHECK(!create(&format, queueCallback, NULL, NULL, NULL, 0, &queue));
    CHECK(!allocate(queue, 80, &a) && !allocate(queue, 40, &b));
    a->used = 32; b->used = 20;
    CHECK(!append(queue, a, 0, NULL));
    memset(&time, 0xff, sizeof(time));
    CHECK(!timed(queue, b, 0, NULL, 0, 0, 0, NULL, NULL, &time));
    CHECK(time.sample == 8 && time.flags == 1 && !time.reserved);
    CHECK(!reset(queue));
    CHECK(!timed(queue, b, 0, NULL, 0, 0, 0, NULL, NULL, &time));
    CHECK(time.sample == 0 && time.flags == 1);
    CHECK(!dispose(queue, true));
}

static unsigned orientationEvents;
@interface RotationProbe : NSObject
- (void)changed:(NSNotification *)notification;
@end
@implementation RotationProbe
- (void)changed:(NSNotification *)notification {
    BOOL before = orientationEvents == 0;
    CHECK([[notification name] isEqualToString:before ? @"UIApplicationWillChangeStatusBarOrientationNotification" : @"UIApplicationDidChangeStatusBarOrientationNotification"]);
    CHECK([(UIApplication *)[notification object] statusBarOrientation] == (before ? 1 : 3));
    NSNumber *value = [[notification userInfo] objectForKey:@"UIApplicationStatusBarOrientationUserInfoKey"];
    CHECK([value intValue] == (before ? 3 : 1));
    ++orientationEvents;
}
@end

@interface NSOperation : NSObject
- (void)cancel;
- (BOOL)isFinished;
- (void)addObserver:(id)observer forKeyPath:(NSString *)key options:(NSUInteger)options context:(void *)context;
- (void)removeObserver:(id)observer forKeyPath:(NSString *)key;
@end
@interface NSOperationQueue : NSObject
- (void)setSuspended:(BOOL)value;
- (void)addOperation:(NSOperation *)op;
- (NSUInteger)operationCount;
@end
static volatile int completedOps;
@interface CountOp : NSOperation
@end
@implementation CountOp
- (void)main { ++completedOps; }
@end

extern NSString * const NSKeyValueChangeKindKey;
extern NSString * const NSKeyValueChangeNewKey;
static unsigned observed;
@interface FinishProbe : NSObject
@end
@implementation FinishProbe
- (void)observeValueForKeyPath:(NSString *)key ofObject:(NSOperation *)op change:(NSDictionary *)change context:(void *)context {
    CHECK(context == &observed && [key isEqualToString:@"isFinished"]);
    NSNumber *old = [change objectForKey:@"old"], *value = [change objectForKey:NSKeyValueChangeNewKey];
    CHECK([[change objectForKey:NSKeyValueChangeKindKey] intValue] == 1);
    if (observed == 0) CHECK(!old && value && ![value intValue] && ![op isFinished]);
    if (observed == 1) CHECK(old && !value && [[change objectForKey:@"notificationIsPrior"] intValue] && ![op isFinished]);
    if (observed == 2) CHECK(old && ![old intValue] && [value intValue] && [op isFinished]);
    ++observed;
}
@end

static void operations(void) {
    NSOperationQueue *queue = [NSOperationQueue new];
    CountOp *first = [CountOp new], *cancelled = [CountOp new];
    FinishProbe *probe = [FinishProbe new];
    [first addObserver:probe forKeyPath:@"isFinished" options:15 context:&observed];
    [queue setSuspended:YES];
    [queue addOperation:first]; [queue addOperation:cancelled]; [cancelled cancel];
    CHECK([queue operationCount] == 2 && completedOps == 0);
    [queue setSuspended:NO];
    for (int i = 0; [queue operationCount] && i < 200; ++i) usleep(10000);
    CHECK([queue operationCount] == 0 && [first isFinished] && [cancelled isFinished] && completedOps == 1);
    CHECK(observed == 3);
    [first removeObserver:probe forKeyPath:@"isFinished"];
    [probe release]; [first release]; [cancelled release]; [queue release];
}
static void hexScanner(void) {
    unsigned value = 7;
    NSScanner *scanner = [NSScanner scannerWithString:@"  0x1Fe!"];
    CHECK([scanner scanHexInt:&value] && value == 510 && [scanner scanLocation] == 7);
    CHECK(![scanner scanHexInt:&value] && value == 510 && [scanner scanLocation] == 7);
    scanner = [NSScanner scannerWithString:@"fffffffff"];
    CHECK([scanner scanHexInt:&value] && value == 0xffffffff && [scanner scanLocation] == 9);
    scanner = [NSScanner scannerWithString:@"  aB"];
    CHECK([scanner scanHexInt:NULL] && [scanner scanLocation] == 4);
    CHECK(![scanner scanHexInt:NULL]);
}

@interface UIView (LayoutRequests)
- (void)setNeedsLayout;
- (void)layoutIfNeeded;
- (void)performSelector:(SEL)sel withObject:(id)object afterDelay:(double)delay;
@end
static unsigned layouts, delayed;
@interface LayoutProbe : UIView
@end
@implementation LayoutProbe
- (void)layoutSubviews { ++layouts; }
- (void)finished { ++delayed; }
@end

@interface CAGradientLayer : CALayer
- (void)setColors:(NSArray *)colors;
- (void)displayIfNeeded;
@end
@interface NSURLRequest : NSObject
+ (id)requestWithURL:(NSURL *)url;
@end
@interface NSURLResponse : NSObject
- (NSURL *)URL;
- (long long)expectedContentLength;
@end
@interface NSURLConnection : NSObject
+ (NSData *)sendSynchronousRequest:(id)request returningResponse:(NSURLResponse **)response error:(id *)error;
@end
@interface NSData (LocalResource)
- (NSUInteger)length;
@end
static void localRequests(void) {
    NSString *path = [[NSBundle mainBundle] pathForResource:@"sample" ofType:@"wav"];
    NSURL *url = [NSURL fileURLWithPath:path];
    NSURLResponse *response = nil;
    id error = nil;
    NSData *data = [NSURLConnection sendSynchronousRequest:[NSURLRequest requestWithURL:url]
                                          returningResponse:&response error:&error];
    CHECK(data && [data length] == 50 && [response URL] == url && !error);
    CHECK([response expectedContentLength] == [data length]);
    url = [NSURL fileURLWithPath:@"/missing-fixture.wav"];
    data = [NSURLConnection sendSynchronousRequest:[NSURLRequest requestWithURL:url]
                                 returningResponse:&response error:&error];
    CHECK(!data && !response && error);
}

static void gradientAndLayout(void) {
    LayoutProbe *view = [[LayoutProbe alloc] initWithFrame:CGRectMake(0, 0, 1, 1)];
    [view layoutIfNeeded];
    unsigned initial = layouts;
    [view setNeedsLayout];
    [view setNeedsLayout];
    [view layoutIfNeeded];
    [view performSelector:@selector(finished) withObject:view afterDelay:0.0];
    [[NSRunLoop currentRunLoop] runUntilDate:[NSDate dateWithTimeIntervalSinceNow:0.1]];
    CHECK(layouts == initial + 1 && delayed == 1);
    [view release];

    CAGradientLayer *layer = [CAGradientLayer new];
    [layer setBounds:CGRectMake(0, 0, 2, 2)];
    CGColorRef red = CGColorCreateGenericRGB(1, 0, 0, 1);
    CGColorRef blue = CGColorCreateGenericRGB(0, 0, 1, 1);
    [layer setColors:[NSArray arrayWithObjects:(id)red, (id)blue, nil]];
    [(id)red release]; [(id)blue release];
    [layer displayIfNeeded];
    CGImageRef image = (CGImageRef)[layer contents];
    CHECK(image && CGImageGetHeight(image) == 2);
    CFDataRef data = CGDataProviderCopyData(CGImageGetDataProvider(image));
    const unsigned char *px = CFDataGetBytePtr(data);
    size_t stride = CGImageGetWidth(image) * 4;
    CHECK(px[0] > px[2] && px[stride] < px[stride + 2] && px[3] == 255);
    CFRelease(data);
    [layer release];
}

@interface CALayer (AnimationProbe)
- (void)addAnimation:(id)animation forKey:(NSString *)key;
@end
@interface CABasicAnimation (ProbeValues)
- (NSString *)keyPath;
- (NSNumber *)fromValue;
@end
@interface NSNumber (ProbeFloat)
- (float)floatValue;
@end
@interface UIView (AnimationBlocks)
+ (void)beginAnimations:(NSString *)name context:(void *)context;
+ (void)setAnimationDuration:(double)seconds;
+ (void)setAnimationBeginsFromCurrentState:(BOOL)value;
+ (void)commitAnimations;
- (void)setAlpha:(float)value;
@end
static float lastFrom;
@interface CaptureLayer : CALayer
@end
@implementation CaptureLayer
- (void)addAnimation:(CABasicAnimation *)animation forKey:(NSString *)key {
    if ([[animation keyPath] isEqualToString:@"opacity"]) lastFrom = [[animation fromValue] floatValue];
    [super addAnimation:animation forKey:key];
}
@end
@interface CaptureView : UIView
@end
@implementation CaptureView
+ (Class)layerClass { return [CaptureLayer class]; }
@end
static void retargetAnimation(void) {
    UIView *view = [[CaptureView alloc] initWithFrame:CGRectMake(0,0,8,8)];
    [UIView beginAnimations:nil context:NULL];
    [UIView setAnimationDuration:5];
    [view setAlpha:0.25];
    [UIView commitAnimations];
    CHECK(lastFrom == 1);
    [UIView beginAnimations:nil context:NULL];
    [UIView setAnimationBeginsFromCurrentState:YES];
    [view setAlpha:0.75];
    [UIView commitAnimations];
    CHECK(lastFrom > 0.95);
    [view release];
}

static void imageContexts(void) {
    void (*begin)(CGSize) = dlsym(RTLD_DEFAULT, "UIGraphicsBeginImageContext");
    void (*end)(void) = dlsym(RTLD_DEFAULT, "UIGraphicsEndImageContext");
    CGContextRef (*current)(void) = dlsym(RTLD_DEFAULT, "UIGraphicsGetCurrentContext");
    UIImage *(*snapshot)(void) = dlsym(RTLD_DEFAULT, "UIGraphicsGetImageFromCurrentImageContext");
    CHECK(begin && end && current && snapshot);
    CGSize size = {1, 2};
    begin(size);
    CGContextRef outer = current();
    CHECK(outer);
    [[UIImage imageNamed:@"frame.png"] drawAtPoint:(CGPoint){0,0}];
    [[UIImage imageNamed:@"other.png"] drawAtPoint:(CGPoint){0,1}];
    UIImage *source = snapshot();
    begin(size);
    CHECK(current() && current() != outer);
    [source drawAtPoint:(CGPoint){0,0}];
    CFDataRef data = CGDataProviderCopyData(CGImageGetDataProvider([snapshot() CGImage]));
    const unsigned char expected[] = {255,0,0,255,0,255,0,255};
    CHECK(CFDataGetLength(data) == sizeof(expected) && !memcmp(CFDataGetBytePtr(data), expected, sizeof(expected)));
    CFRelease(data);
    end(); CHECK(current() == outer);
    end(); CHECK(!current());
}

static void ui(void) {
    UIApplication *app = [UIApplication new];
    [app setStatusBarHidden:NO];
    CGRect bar = [app statusBarFrame];
    CHECK(bar.size.width == 320 && bar.size.height == 20 && bar.origin.y == 0);
    NSNotificationCenter *center = [NSNotificationCenter defaultCenter];
    RotationProbe *probe = [RotationProbe new];
    [center addObserver:probe selector:@selector(changed:) name:@"UIApplicationWillChangeStatusBarOrientationNotification" object:app];
    [center addObserver:probe selector:@selector(changed:) name:@"UIApplicationDidChangeStatusBarOrientationNotification" object:app];
    [app setStatusBarOrientation:3];
    [app setStatusBarOrientation:3];
    CHECK(orientationEvents == 2);
    UIViewController *controller = [UIViewController new];
    CHECK([controller interfaceOrientation] == 3);
    [controller release];
    [center removeObserver:probe];
    [probe release];
    bar = [app statusBarFrame];
    CHECK(bar.size.width == 20 && bar.size.height == 480);
    CGRect available = [[UIScreen mainScreen] applicationFrame];
    CHECK(available.size.width == 300 && available.size.height == 480);
    [app setStatusBarHidden:YES];
    bar = [app statusBarFrame];
    CHECK(bar.size.width == 0 && bar.size.height == 0);
    [app setStatusBarOrientation:1];
    UIView *parent = [[UIView alloc] initWithFrame:CGRectMake(0, 0, 320, 480)];
    UIView *child = [[UIView alloc] initWithFrame:CGRectMake(0, 0, 320, 480)];
    [child setAutoresizingMask:18];
    [parent addSubview:child];
    [parent setFrame:CGRectMake(0, 0, 480, 320)];
    CHECK([child frame].size.width == 480 && [child frame].size.height == 320);
    [parent setAutoresizesSubviews:NO];
    [parent setBounds:CGRectMake(0, 0, 100, 100)];
    CHECK([child frame].size.width == 480);
    [child release]; [parent release];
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
    CHECK([@"aBc" compare:@"Abc" options:3] == 0);
    operations(); NSLog(@"PASS operations");
    strings(); hexScanner(); NSLog(@"PASS strings and hex scanner");
    providers(); NSLog(@"PASS provider");
    bitmapAndLocale();
    extern const double kCFAbsoluteTimeIntervalSince1970;
    CHECK(kCFAbsoluteTimeIntervalSince1970 == 978307200.0);
    NSLog(@"PASS bitmap, clipping, locale and epoch");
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
    audio(); waveStream(); queueTimes(); NSLog(@"PASS audio");
    char legacy[32];
    const char *bsdFormat = "%D/%U";
    CHECK(snprintf(legacy, sizeof(legacy), bsdFormat, -42L, 4294967295UL) == 14);
    CHECK(strcmp(legacy, "-42/4294967295") == 0);
    localRequests(); NSLog(@"PASS local requests");
    gradientAndLayout(); NSLog(@"PASS gradient and layout");
    retargetAnimation(); NSLog(@"PASS animation retargeting");
    imageContexts(); NSLog(@"PASS image context coordinates and nesting");
    ui(); NSLog(@"PASS UIKit");
    [pool drain];
    NSLog(@"ABYSS COMPATIBILITY PASS");
    return 0;
}
