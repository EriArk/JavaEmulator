#include "system_headers.h"
#include <sys/time.h>

@interface UITouch (TapCount)
- (unsigned int)tapCount;
@end

@interface NSSet (TapCheckObjects)
- (NSArray *)allObjects;
@end

@interface UIView (TapCheckMultitouch)
- (void)setMultipleTouchEnabled:(BOOL)enabled;
@end

@interface TapView : UIView
@end
@implementation TapView
- (void)report:(NSSet *)touches phase:(NSString *)phase {
    struct timeval now;
    gettimeofday(&now, NULL);
    NSArray *contacts = [touches allObjects];
    for (NSUInteger i = 0; i < [contacts count]; i++) {
        UITouch *touch = [contacts objectAtIndex:i];
        CGPoint point = [touch locationInView:self];
        NSLog(@"TapCheck %@ %u at %d %d id=%p x=%d y=%d", phase, [touch tapCount],
              (int)now.tv_sec, (int)now.tv_usec, touch, (int)point.x, (int)point.y);
    }
}
- (void)touchesBegan:(NSSet *)touches withEvent:(UIEvent *)event {
    [self report:touches phase:@"began"];
}
- (void)touchesMoved:(NSSet *)touches withEvent:(UIEvent *)event {
    [self report:touches phase:@"moved"];
}
- (void)touchesEnded:(NSSet *)touches withEvent:(UIEvent *)event {
    [self report:touches phase:@"ended"];
}
@end

@interface TapDelegate : NSObject
@end
@implementation TapDelegate
- (void)applicationDidFinishLaunching:(id)application {
    UIWindow *window = [[UIWindow alloc] initWithFrame:[[UIScreen mainScreen] applicationFrame]];
    TapView *view = [[TapView alloc] initWithFrame:[window bounds]];
    [view setMultipleTouchEnabled:YES];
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
