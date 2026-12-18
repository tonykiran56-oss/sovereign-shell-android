cmake_minimum_required(VERSION 3.22.1)
project(sovereign_llama LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(LLAMA_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/llama.cpp")

add_library(sovereign_llama SHARED
    sovereign_llama_jni.cpp
)

find_library(log-lib log)
find_library(android-lib android)

if(EXISTS "${LLAMA_CPP_DIR}/CMakeLists.txt")
    message(STATUS "Sovereign Shell: Building with llama.cpp from ${LLAMA_CPP_DIR}")

    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
    set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)

    add_subdirectory("${LLAMA_CPP_DIR}" llama_cpp_build EXCLUDE_FROM_ALL)

    target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_HAS_LLAMA_CPP=1)
    target_include_directories(sovereign_llama PRIVATE
        "${LLAMA_CPP_DIR}/include"
        "${LLAMA_CPP_DIR}/ggml/include"
    )
    target_link_libraries(sovereign_llama PRIVATE
        llama
        ${log-lib}
        ${android-lib}
    )
else()
    message(STATUS "Sovereign Shell: llama.cpp source not found at ${LLAMA_CPP_DIR}; building JNI bridge in stub-ready mode")
    target_compile_definitions(sovereign_llama PRIVATE SOVEREIGN_HAS_LLAMA_CPP=0)
    target_link_libraries(sovereign_llama PRIVATE
        ${log-lib}
        ${android-lib}
    )
endif()
