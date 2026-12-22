cmake_minimum_required(VERSION 3.22.1)
project(rembrandt_llama_jni LANGUAGES C CXX)

option(REMBRANDT_WITH_LLAMA_CPP "Fetch and compile llama.cpp for Android" OFF)

add_library(rembrandt_llama_jni SHARED llama_jni.cpp)
target_compile_features(rembrandt_llama_jni PRIVATE cxx_std_17)

if(REMBRANDT_WITH_LLAMA_CPP)
    include(FetchContent)
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
    set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
    set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
    FetchContent_Declare(
        llama_cpp
        GIT_REPOSITORY https://github.com/ggml-org/llama.cpp.git
        GIT_TAG b13491
        GIT_SHALLOW TRUE
    )
    FetchContent_MakeAvailable(llama_cpp)
    target_compile_definitions(rembrandt_llama_jni PRIVATE REMBRANDT_WITH_LLAMA_CPP=1)
    target_link_libraries(rembrandt_llama_jni PRIVATE llama)
else()
    message(STATUS "llama.cpp native backend disabled. Configure with -PwithLlamaCpp=true to build it.")
endif()

find_library(log-lib log)
target_link_libraries(rembrandt_llama_jni PRIVATE ${log-lib})
