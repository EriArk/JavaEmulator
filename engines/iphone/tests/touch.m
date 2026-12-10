#include "system_headers.h"
#include <sys/time.h>

@interface UITouch (TapCount)
- (unsigned int)tapCount;
@end

@interface TapView : UIView
@end
@implementation TapView
- (void)touchesBegan:(NSSet *)touches withEvent:(UIEvent *)event {
    UITouch *touch = [touches anyObject];
    struct timeval now;
    gettimeofday(&now, NULL);
    NSLog(@"TapCheck began %u at %d %d", [touch tapCount], (int)now.tv_sec, (int)now.tv_usec);
}
- (void)touchesEnded:(NSSet *)touches withEvent:(UIEvent *)event {
    UITouch *touch = [touches anyObject];
    NSLog(@"TapCheck ended %u", [touch tapCount]);
}
@end

@interface TapDelegate : NSObject
@end
@implementation TapDelegate
- (void)applicationDidFinishLaunching:(id)application {
    UIWindow *window = [[UIWindow alloc] initWithFrame:[[UIScreen mainScreen] applicationFrame]];
    TapView *view = [[TapView alloc] initWithFrame:[window bounds]];
    [view setBackgroundColor:[UIColor blueColor]];
    [window addSubview:view];
    [view release];
    [window makeKeyAndVisible];
    NSLog(@"TapCheck ready");
}
@end

int main(int argc, char **argv) {
    NSAutoreleasePool *pool = [NSAutoreleasePool new];
    int result = UIApplicationMain(argc, argv, 0, NSStringFromClass([TapDelegate class]));
    [pool release];
    return result;
}
