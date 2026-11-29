LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := abyssjskysound
LOCAL_SRC_FILES := render.cpp smaf/smaf_file.cpp smaf/smaf_voice.cpp smaf/ma_fm_core.cpp smaf/ma_player.cpp
LOCAL_CPPFLAGS := -std=c++17 -fexceptions
include $(BUILD_SHARED_LIBRARY)
