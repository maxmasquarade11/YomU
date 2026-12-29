cmake_minimum_required(VERSION 3.18)
project(yomu-enhance LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# =====================================================================================
# 1) CPU resampler & guided denoise — built for all ABIs.
# =====================================================================================
add_library(yomu-enhance SHARED
    lanczos3.cpp
    guided.cpp
)

target_include_directories(yomu-enhance PRIVATE "${CMAKE_SOURCE_DIR}")
target_compile_options(yomu-enhance PRIVATE -O3)

target_link_libraries(yomu-enhance
    android
    log
    jnigraphics
)

# =====================================================================================
# 2) GPU upscaler (ncnn + Vulkan FP16) — optional, arm64-v8a only.
#
# Built as a separate shared library because ncnn exports -fno-rtti;-fno-exceptions.
# Pass -DNCNN_SDK_DIR=<path> (or env NCNN_SDK_DIR). If absent, build skips it cleanly.
# =====================================================================================
set(NCNN_SDK_DIR "${NCNN_SDK_DIR}" CACHE PATH "Path to the ncnn Android Vulkan SDK")
if(NOT NCNN_SDK_DIR AND DEFINED ENV{NCNN_SDK_DIR})
    set(NCNN_SDK_DIR "$ENV{NCNN_SDK_DIR}")
endif()

set(YOMU_NCNN_FOUND FALSE)
if(ANDROID_ABI STREQUAL "arm64-v8a" AND NCNN_SDK_DIR)
    if(EXISTS "${NCNN_SDK_DIR}/${ANDROID_ABI}/lib/cmake/ncnn/ncnnConfig.cmake"
       OR EXISTS "${NCNN_SDK_DIR}/${ANDROID_ABI}/lib/cmake/ncnn/ncnn-config.cmake")
        set(YOMU_NCNN_FOUND TRUE)
    endif()
endif()

if(YOMU_NCNN_FOUND)
    message(STATUS "yomu-upscale-jni: using ncnn SDK at ${NCNN_SDK_DIR}")
    set(ncnn_DIR "${NCNN_SDK_DIR}/${ANDROID_ABI}/lib/cmake/ncnn")
    find_package(ncnn REQUIRED)
    find_package(Threads REQUIRED)

    file(GLOB GLSLC_CANDIDATES
        "${ANDROID_NDK}/shader-tools/*/glslc.exe"
        "${ANDROID_NDK}/shader-tools/*/glslc"
    )
    if(GLSLC_CANDIDATES)
        list(GET GLSLC_CANDIDATES 0 GLSLC_EXECUTABLE)
    else()
        find_program(GLSLC_EXECUTABLE glslc REQUIRED)
    endif()
    message(STATUS "yomu-upscale-jni: using glslc at ${GLSLC_EXECUTABLE}")

    set(GENERATED_SHADER_DIR "${CMAKE_CURRENT_BINARY_DIR}/generated-shaders")
    file(MAKE_DIRECTORY "${GENERATED_SHADER_DIR}")

    set(FUSED_PREPROC_SHADER "${CMAKE_CURRENT_SOURCE_DIR}/waifu2x_fused_preproc.comp")
    set(FUSED_POSTPROC_SHADER "${CMAKE_CURRENT_SOURCE_DIR}/waifu2x_fused_postproc.comp")
    set(PREPROC_FP16_INC "${GENERATED_SHADER_DIR}/waifu2x_fused_preproc_fp16.inc")
    set(POSTPROC_FP16_INC "${GENERATED_SHADER_DIR}/waifu2x_fused_postproc_fp16.inc")
    set(PREPROC_FP32_INC "${GENERATED_SHADER_DIR}/waifu2x_fused_preproc_fp32.inc")
    set(POSTPROC_FP32_INC "${GENERATED_SHADER_DIR}/waifu2x_fused_postproc_fp32.inc")
    set(FUSED_SHADER_OUTPUTS
        "${PREPROC_FP16_INC}"
        "${POSTPROC_FP16_INC}"
        "${PREPROC_FP32_INC}"
        "${POSTPROC_FP32_INC}"
    )

    add_custom_command(
        OUTPUT ${FUSED_SHADER_OUTPUTS}
        COMMAND "${GLSLC_EXECUTABLE}" -fshader-stage=compute --target-env=vulkan1.0 -DFUSED_FP16=1 -mfmt=c "${FUSED_PREPROC_SHADER}" -o "${PREPROC_FP16_INC}"
        COMMAND "${GLSLC_EXECUTABLE}" -fshader-stage=compute --target-env=vulkan1.0 -DFUSED_FP16=1 -mfmt=c "${FUSED_POSTPROC_SHADER}" -o "${POSTPROC_FP16_INC}"
        COMMAND "${GLSLC_EXECUTABLE}" -fshader-stage=compute --target-env=vulkan1.0 -mfmt=c "${FUSED_PREPROC_SHADER}" -o "${PREPROC_FP32_INC}"
        COMMAND "${GLSLC_EXECUTABLE}" -fshader-stage=compute --target-env=vulkan1.0 -mfmt=c "${FUSED_POSTPROC_SHADER}" -o "${POSTPROC_FP32_INC}"
        DEPENDS "${FUSED_PREPROC_SHADER}" "${FUSED_POSTPROC_SHADER}"
        VERBATIM
    )
    add_custom_target(yomu-fused-shaders DEPENDS ${FUSED_SHADER_OUTPUTS})

    add_library(yomu-upscale-jni SHARED
        waifu2x.cpp
        waifu2x_jni.cpp
    )
    add_dependencies(yomu-upscale-jni yomu-fused-shaders)

    target_include_directories(yomu-upscale-jni PRIVATE
        "${CMAKE_SOURCE_DIR}"
        "${GENERATED_SHADER_DIR}"
    )
    target_compile_options(yomu-upscale-jni PRIVATE -O3)

    target_link_libraries(yomu-upscale-jni
        ncnn
        android
        log
        jnigraphics
        dl
        Threads::Threads
    )
else()
    message(STATUS "yomu-upscale-jni: skipped (ABI=${ANDROID_ABI}, NCNN_SDK_DIR='${NCNN_SDK_DIR}')")
endif()
