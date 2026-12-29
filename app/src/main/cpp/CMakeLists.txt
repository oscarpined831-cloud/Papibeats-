cmake_minimum_required(VERSION 3.22.1)
project(papibeats_v2_core LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Official Google Oboe 1.9.3 (headers + prebuilt ABI liboboe.so packaged via jniLibs)
# Direct CMake linking avoids AGP 9.0 + OpenJDK 25 Prefab stderr false-failure bug.
add_library(oboe_prebuilt SHARED IMPORTED)
set_target_properties(oboe_prebuilt PROPERTIES
    IMPORTED_LOCATION "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/liboboe.so"
    INTERFACE_INCLUDE_DIRECTORIES "${CMAKE_CURRENT_SOURCE_DIR}/third_party/oboe/include"
)

add_library(papibeats_core SHARED
    DspPipeline.cpp
    OboeAudioEngine.cpp
    NativeBridge.cpp
)

target_include_directories(papibeats_core PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_link_libraries(papibeats_core
    PRIVATE
        oboe_prebuilt
        log
        android
)
