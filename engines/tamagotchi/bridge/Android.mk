LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := abysstama
LOCAL_SRC_FILES := ../../gameking/tama/pet.c ../../gameking/tama/vendor/hw.c
LOCAL_CFLAGS := -O2 -std=gnu11
LOCAL_LDFLAGS := -Wl,-z,max-page-size=16384
include $(BUILD_SHARED_LIBRARY)
