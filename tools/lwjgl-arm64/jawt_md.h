/* Compatibility for building LWJGL 2 against a modern JDK: Apple's JavaVM.framework (removed from the
   macOS SDK) defined JAWT_MacOSXDrawingSurfaceInfo. Only used for Display.setParent (AWT embedding). */
#ifndef VORTEX_JAWT_MD_COMPAT
#define VORTEX_JAWT_MD_COMPAT
#include_next <jawt_md.h>
#ifdef __OBJC__
#import <Cocoa/Cocoa.h>
typedef struct JAWT_MacOSXDrawingSurfaceInfo {
    NSView *cocoaViewRef;
} JAWT_MacOSXDrawingSurfaceInfo;
#else
typedef struct JAWT_MacOSXDrawingSurfaceInfo { void *cocoaViewRef; } JAWT_MacOSXDrawingSurfaceInfo;
#endif
#ifndef JAWT_MACOSX_USE_CALAYER
#define JAWT_MACOSX_USE_CALAYER 0x80000000
#endif
#endif
