# Used by the Gradle/Android Studio build only. The platform build uses Android.bp;
# keep the compiler flags in sync with libjni_latinime there.

LOCAL_PATH := $(call my-dir)

rwildcard = $(foreach d,$(wildcard $(1)/*),$(call rwildcard,$(d),$(2)) $(filter $(2),$(d)))

include $(CLEAR_VARS)

LOCAL_MODULE := jni_latinime

LOCAL_C_INCLUDES := $(LOCAL_PATH)/src

LOCAL_SRC_FILES := $(patsubst $(LOCAL_PATH)/%,%, \
    $(wildcard $(LOCAL_PATH)/*.cpp) \
    $(call rwildcard,$(LOCAL_PATH)/src,%.cpp))

LOCAL_CFLAGS := -Werror -Wall -Wextra -Weffc++ -Wformat=2 -Wcast-qual -Wcast-align \
    -Wwrite-strings -Wfloat-equal -Wpointer-arith -Winit-self -Wredundant-decls \
    -Woverloaded-virtual -Wsign-promo -Wno-system-headers -Wno-format-nonliteral \
    -Wno-unused-parameter -Wno-unused-function

# Diagnostics that the NDK's newer clang enables through -Wall/-Wextra.
LOCAL_CFLAGS += -Wno-vla-cxx-extension -Wno-deprecated-copy

include $(BUILD_SHARED_LIBRARY)
