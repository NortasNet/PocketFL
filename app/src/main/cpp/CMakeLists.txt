cmake_minimum_required(VERSION 3.22.1)
project(pocketfl_engine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(ENGINE_CORE_SOURCES
    utils/WavLoader.cpp
    utils/Sf2Parser.cpp
    plugins/PluginRegistry.cpp
    plugins/instruments/ThreeOscSynth.cpp
    plugins/instruments/FmSynth.cpp
    plugins/instruments/SubtractiveSynth.cpp
    plugins/instruments/SamplerPlugin.cpp
    plugins/instruments/SoundFont2Plugin.cpp
    plugins/fx/ParametricEqPlugin.cpp
    plugins/fx/ReverbPlugin.cpp
    plugins/fx/DelayPlugin.cpp
    plugins/fx/CompressorPlugin.cpp
    plugins/fx/DistortionPlugin.cpp
    plugins/fx/ChorusPlugin.cpp
    engine/SequencerEngine.cpp
    engine/MixerEngine.cpp
    engine/AudioEngine.cpp
)

if(ANDROID)
    add_library(pocketfl_engine SHARED
        ${ENGINE_CORE_SOURCES}
        engine/AAudioEngine.cpp
        jni_bridge.cpp
    )

    target_include_directories(pocketfl_engine PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})

    find_library(log-lib log)
    find_library(aaudio-lib aaudio)

    target_link_libraries(pocketfl_engine
        ${aaudio-lib}
        ${log-lib}
    )
else()
    # Host standalone test target (compiles core engine without AAudio/JNI)
    add_library(pocketfl_core STATIC ${ENGINE_CORE_SOURCES})
    target_include_directories(pocketfl_core PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})
    target_compile_definitions(pocketfl_core PUBLIC POCKETFL_HOST_BUILD=1)

    add_executable(pocketfl_dsp_tests tests/dsp_tests.cpp)
    target_link_libraries(pocketfl_dsp_tests PRIVATE pocketfl_core)
endif()
